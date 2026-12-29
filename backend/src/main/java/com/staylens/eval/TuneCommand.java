package com.staylens.eval;

import com.staylens.ai.ChatClient;
import com.staylens.eval.EvalFiles.Judgment;
import com.staylens.eval.EvalFiles.Qrels;
import com.staylens.eval.EvalFiles.Query;
import com.staylens.search.HybridSearchRepository.Fusion;
import com.staylens.search.HybridSearchService;
import com.staylens.search.SearchMode;
import com.staylens.search.SearchTuning;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/**
 * {@code tune}: pick ranking knobs per search mode without overfitting the reported numbers.
 *
 * <ol>
 *   <li>Split the 60 queries once, with a fixed seed, into 30 dev and 30 test queries.</li>
 *   <li>For every configuration in a grid (candidate depth, RRF k and weights, listing roll-up),
 *       rank the dev queries; any top-10 listing not yet in {@code qrels.json} is graded by the same
 *       judge and rubric as {@code judge}, so no configuration is penalised for surfacing new listings.</li>
 *   <li>Choose each mode's configuration on dev only: the smallest candidate depth within
 *       {@link #TOLERANCE} of the best dev nDCG@10, since depth is what costs latency.</li>
 *   <li>Report the chosen and original configurations on the 30 held-out test queries.</li>
 * </ol>
 * Writes {@code data/eval/tuning.md} and the extra judgments into {@code qrels.json}.
 */
@Component
public class TuneCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TuneCommand.class);
    static final long SPLIT_SEED = 2026;
    static final int K = 10;
    /** Dev nDCG@10 within this of the best counts as a tie; the cheaper (smaller depth) config wins. */
    static final double TOLERANCE = 0.002;

    private final HybridSearchService search;
    private final JudgeCommand judge;
    private final Judges judges;

    public TuneCommand(HybridSearchService search, JudgeCommand judge, Judges judges) {
        this.search = search;
        this.judge = judge;
        this.judges = judges;
    }

    /** Grid for one mode. Weights only matter for hybrid (a single ranking's order ignores its weight). */
    static List<SearchTuning> grid(SearchMode mode) {
        List<SearchTuning> out = new ArrayList<>();
        out.add(SearchTuning.ORIGINAL);
        double[][] rollups = {{1, 1}, {3, 1}, {3, 0.5}, {5, 1}, {5, 0.5}, {10, 1}, {10, 0.5}};
        double[] wVecs = mode == SearchMode.HYBRID ? new double[]{0.5, 1, 1.5, 2} : new double[]{1};
        for (int depth : new int[]{100, 300, 600}) {
            for (int k : new int[]{10, 60}) {
                for (double wV : wVecs) {
                    for (double[] r : rollups) {
                        var t = new SearchTuning(depth, new Fusion(k, 1.0, wV), (int) r[0], r[1]);
                        if (!t.equals(SearchTuning.ORIGINAL)) out.add(t);
                    }
                }
            }
        }
        return out;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (args.getNonOptionArgs().isEmpty() || !args.getNonOptionArgs().getFirst().equals("tune")) return;
        long t0 = System.currentTimeMillis();
        List<Query> queries = EvalFiles.readList("queries.json", Query.class);
        List<Query> shuffled = new ArrayList<>(queries);
        Collections.shuffle(shuffled, new Random(SPLIT_SEED));
        int half = shuffled.size() / 2;
        List<Query> dev = sorted(shuffled.subList(0, half));
        List<Query> test = sorted(shuffled.subList(half, shuffled.size()));
        Map<String, String> text = new HashMap<>();
        queries.forEach(q -> text.put(q.id(), q.query()));

        Qrels qrels = EvalFiles.read("qrels.json", Qrels.class);
        Map<String, Judgment> judged = new ConcurrentHashMap<>();
        qrels.judgments().forEach(j -> judged.put(JudgeCommand.key(j.queryId(), j.listingId()), j));
        int before = judged.size();
        ChatClient chat = judges.client(judges.relevanceModel());

        // 1. Dev: rank every configuration, judge what's new, score.
        Map<SearchMode, List<Scored>> devScores = new EnumMap<>(SearchMode.class);
        Map<SearchMode, Map<SearchTuning, Map<String, List<Long>>>> devRuns = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            Map<SearchTuning, Map<String, List<Long>>> runs = new LinkedHashMap<>();
            for (SearchTuning t : grid(m)) runs.put(t, rankAll(dev, m, t));
            devRuns.put(m, runs);
            log.info("tune: ranked {} dev configurations for {}", runs.size(), m.json());
        }
        judgeMissing(devRuns.values().stream().flatMap(r -> r.values().stream()).toList(), text, chat, judged);
        Map<String, Map<Long, Integer>> grades = gradeMap(judged);
        for (SearchMode m : SearchMode.values()) {
            List<Scored> scored = new ArrayList<>();
            devRuns.get(m).forEach((t, run) -> scored.add(new Scored(t, perQuery(dev, run, grades))));
            devScores.put(m, scored);
        }

        // 2. Choose on dev only, latency-aware: among configs within TOLERANCE of the best dev nDCG,
        //    take the smallest depth (depth drives latency), then the higher dev score, then grid
        //    order (the original comes first, so it keeps exact ties).
        Map<SearchMode, SearchTuning> chosen = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            double top = devScores.get(m).stream().mapToDouble(Scored::mean).max().orElseThrow();
            Scored pick = null;
            for (Scored s : devScores.get(m)) {
                if (s.mean() < top - TOLERANCE) continue;
                if (pick == null || s.tuning().depth() < pick.tuning().depth()
                        || (s.tuning().depth() == pick.tuning().depth() && s.mean() > pick.mean() + 1e-9)) pick = s;
            }
            chosen.put(m, pick.tuning());
        }

        // 3. Test: chosen vs original, judged the same way.
        Map<SearchMode, Map<String, List<Long>>> testChosen = new EnumMap<>(SearchMode.class);
        Map<SearchMode, Map<String, List<Long>>> testOrig = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            testChosen.put(m, rankAll(test, m, chosen.get(m)));
            testOrig.put(m, rankAll(test, m, SearchTuning.ORIGINAL));
        }
        List<Map<String, List<Long>>> testRuns = new ArrayList<>(testChosen.values());
        testRuns.addAll(testOrig.values());
        judgeMissing(testRuns, text, chat, judged);
        Map<String, Map<Long, Integer>> finalGrades = gradeMap(judged);

        Map<SearchMode, double[]> tc = new EnumMap<>(SearchMode.class), to = new EnumMap<>(SearchMode.class);
        Map<SearchMode, double[]> dc = new EnumMap<>(SearchMode.class), dorig = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            tc.put(m, perQuery(test, testChosen.get(m), finalGrades));
            to.put(m, perQuery(test, testOrig.get(m), finalGrades));
            dc.put(m, perQuery(dev, devRuns.get(m).get(chosen.get(m)), finalGrades));
            dorig.put(m, perQuery(dev, devRuns.get(m).get(SearchTuning.ORIGINAL), finalGrades));
        }

        // 4. Latency of the chosen configs (warm, in-process, embedding cached).
        Map<SearchMode, Double> latency = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            for (Query q : test) search.rankListings(q.query(), m, K, chosen.get(m));
            long s = System.nanoTime();
            for (Query q : test) search.rankListings(q.query(), m, K, chosen.get(m));
            latency.put(m, (System.nanoTime() - s) / 1e6 / test.size());
        }

        // 5. Save judgments (originals first, unchanged) and the report.
        List<Judgment> all = new ArrayList<>(qrels.judgments());
        Set<String> had = new LinkedHashSet<>();
        qrels.judgments().forEach(j -> had.add(JudgeCommand.key(j.queryId(), j.listingId())));
        judged.values().stream()
                .filter(j -> !had.contains(JudgeCommand.key(j.queryId(), j.listingId())))
                .sorted(Comparator.comparing(Judgment::queryId).thenComparingLong(Judgment::listingId))
                .forEach(all::add);
        var m0 = qrels.meta();
        String pooling = m0.pooling().contains("tune") ? m0.pooling()
                : m0.pooling() + "; plus the top-10 of every `tune` configuration on its query split";
        EvalFiles.write("qrels.json", new Qrels(new Qrels.Meta(m0.judgeModel(), m0.rubric(), m0.queries(), all.size(),
                pooling, m0.secondJudge()), all));

        String report = report(dev, test, devScores, chosen, tc, to, dc, dorig, latency, before, all.size(),
                (System.currentTimeMillis() - t0) / 1000);
        Files.writeString(EvalFiles.dir().resolve("tuning.md"), report);
        log.info("tune: chosen {}", chosen);
        log.info("tune: test nDCG@10 hybrid {} -> {}, fts {} -> {}, vector {} -> {}",
                f3(Metrics.mean(to.get(SearchMode.HYBRID))), f3(Metrics.mean(tc.get(SearchMode.HYBRID))),
                f3(Metrics.mean(to.get(SearchMode.FTS))), f3(Metrics.mean(tc.get(SearchMode.FTS))),
                f3(Metrics.mean(to.get(SearchMode.VECTOR))), f3(Metrics.mean(tc.get(SearchMode.VECTOR))));
    }

    record Scored(SearchTuning tuning, double[] perQuery) {
        double mean() {
            return Metrics.mean(perQuery);
        }
    }

    private Map<String, List<Long>> rankAll(List<Query> qs, SearchMode m, SearchTuning t) {
        Map<String, List<Long>> out = new LinkedHashMap<>();
        for (Query q : qs) out.put(q.id(), search.rankListings(q.query(), m, K, t));
        return out;
    }

    private void judgeMissing(List<Map<String, List<Long>>> runs, Map<String, String> text, ChatClient chat,
                              Map<String, Judgment> judged) throws Exception {
        Set<String> todo = new LinkedHashSet<>();
        for (var run : runs) {
            run.forEach((qid, ids) -> ids.forEach(id -> {
                String key = JudgeCommand.key(qid, id);
                if (!judged.containsKey(key)) todo.add(key);
            }));
        }
        log.info("tune: {} new (query, listing) pairs to judge", todo.size());
        Semaphore permits = new Semaphore(12);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (String key : todo) {
                String qid = key.substring(0, key.indexOf('#'));
                long id = Long.parseLong(key.substring(key.indexOf('#') + 1));
                fs.add(pool.submit(() -> {
                    permits.acquireUninterruptibly();
                    try {
                        Judgment j = judge.grade(chat, qid, text.get(qid), id);
                        if (j != null) judged.put(key, j);
                    } finally {
                        permits.release();
                    }
                }));
            }
            int i = 0;
            for (Future<?> f : fs) {
                f.get();
                if (++i % 100 == 0) log.info("tune: judged {}/{}", i, todo.size());
            }
        }
    }

    private static Map<String, Map<Long, Integer>> gradeMap(Map<String, Judgment> judged) {
        Map<String, Map<Long, Integer>> out = new HashMap<>();
        judged.values().forEach(j -> out.computeIfAbsent(j.queryId(), k -> new HashMap<>()).put(j.listingId(), j.grade()));
        return out;
    }

    private static double[] perQuery(List<Query> qs, Map<String, List<Long>> run, Map<String, Map<Long, Integer>> grades) {
        double[] out = new double[qs.size()];
        for (int i = 0; i < qs.size(); i++) {
            out[i] = Metrics.ndcgAtK(run.get(qs.get(i).id()), grades.getOrDefault(qs.get(i).id(), Map.of()), K);
        }
        return out;
    }

    private static List<Query> sorted(List<Query> qs) {
        return qs.stream().sorted(Comparator.comparing(Query::id)).toList();
    }

    private static String report(List<Query> dev, List<Query> test, Map<SearchMode, List<Scored>> devScores,
                                 Map<SearchMode, SearchTuning> chosen,
                                 Map<SearchMode, double[]> tc, Map<SearchMode, double[]> to,
                                 Map<SearchMode, double[]> dc, Map<SearchMode, double[]> dorig,
                                 Map<SearchMode, Double> latency, int judgedBefore, int judgedAfter, long secs) {
        SearchMode H = SearchMode.HYBRID, F = SearchMode.FTS, V = SearchMode.VECTOR;
        StringBuilder b = new StringBuilder();
        b.append("# StayLens ranking tuning\n\n");
        b.append("Generated %s in %d s with:\n\n```\nmvn -f backend spring-boot:run -Dspring-boot.run.arguments=tune\n```\n\n"
                .formatted(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES), secs));
        b.append("""
                **Protocol.** The 60 queries were split once (seed %d) into 30 *dev* and 30 *test* queries. \
                Every configuration below was scored on dev only; each mode's configuration was picked on dev as the smallest candidate depth within %s nDCG of the \
                best dev score (depth drives latency), then measured once on test, which played no part in choosing it. FTS and vector get the same \
                search over depth, k and roll-up as hybrid, so the comparison stays fair. Listings a \
                configuration surfaced that had no judgment yet were graded by the same judge and rubric as \
                `judge` (%d judgments before, %d after); unjudged still counts as 0.

                Dev: %s
                Test: %s

                """.formatted(SPLIT_SEED, TOLERANCE, judgedBefore, judgedAfter,
                String.join(", ", dev.stream().map(Query::id).toList()),
                String.join(", ", test.stream().map(Query::id).toList())));

        b.append("## Held-out test results (30 queries)\n\n");
        b.append("| Mode | Original config | Tuned config | nDCG@10 original | nDCG@10 tuned | Warm latency (tuned) |\n|---|---|---|---|---|---|\n");
        for (SearchMode m : List.of(H, F, V)) {
            b.append("| %s | `%s` | `%s` | %s | **%s** | %.1f ms |%n".formatted(m.json(), SearchTuning.ORIGINAL.label(),
                    chosen.get(m).label(), f3(Metrics.mean(to.get(m))), f3(Metrics.mean(tc.get(m))), latency.get(m)));
        }
        double lift = Metrics.mean(tc.get(H)) - Metrics.mean(tc.get(F));
        double p = Metrics.pairedRandomizationP(tc.get(H), tc.get(F), 20_000, 1);
        double liftV = Metrics.mean(tc.get(H)) - Metrics.mean(tc.get(V));
        double pV = Metrics.pairedRandomizationP(tc.get(H), tc.get(V), 20_000, 1);
        double gain = Metrics.mean(tc.get(H)) - Metrics.mean(to.get(H));
        double pGain = Metrics.pairedRandomizationP(tc.get(H), to.get(H), 20_000, 1);
        b.append("\n| Comparison on test (tuned configs) | Δ nDCG@10 | paired randomization p | wins / ties / losses |\n|---|---|---|---|\n");
        b.append("| hybrid vs FTS | %s | %s | %s |%n".formatted(signed(lift), f4(p), wtl(tc.get(H), tc.get(F))));
        b.append("| hybrid vs vector | %s | %s | %s |%n".formatted(signed(liftV), f4(pV), wtl(tc.get(H), tc.get(V))));
        b.append("| hybrid tuned vs hybrid original | %s | %s | %s |%n".formatted(signed(gain), f4(pGain), wtl(tc.get(H), to.get(H))));

        b.append("\n## Dev results (30 queries, used for choosing)\n\n| Mode | nDCG@10 original | nDCG@10 tuned |\n|---|---|---|\n");
        for (SearchMode m : List.of(H, F, V)) {
            b.append("| %s | %s | %s |%n".formatted(m.json(), f3(Metrics.mean(dorig.get(m))), f3(Metrics.mean(dc.get(m)))));
        }
        b.append("\nDev scores are optimistic by construction (the best of many tries); only the test table is a fair estimate.\n");

        for (SearchMode m : List.of(H, F, V)) {
            List<Scored> s = new ArrayList<>(devScores.get(m));
            s.sort(Comparator.comparingDouble(Scored::mean).reversed());
            b.append("\n### Top 10 of %d %s configurations on dev\n\n| Config | dev nDCG@10 |\n|---|---|\n".formatted(s.size(), m.json()));
            for (Scored x : s.subList(0, Math.min(10, s.size()))) {
                b.append("| `%s` | %s |%n".formatted(x.tuning().label(), f3(x.mean())));
            }
        }
        b.append("""

                Knobs: *depth* = candidate reviews each ranking contributes before fusion; *k* = RRF constant; \
                *wF / wV* = weights on the FTS and vector ranks; *topN decay d* = a listing scores \
                Σ d^i · rrf_i over its N best reviews (d = 1 is a plain sum).
                """);
        return b.toString();
    }

    private static String wtl(double[] a, double[] b) {
        int w = 0, t = 0, l = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i] > b[i] + 1e-9) w++;
            else if (b[i] > a[i] + 1e-9) l++;
            else t++;
        }
        return w + " / " + t + " / " + l;
    }

    static String f3(double d) {
        return "%.3f".formatted(d);
    }

    static String f4(double d) {
        return "%.4f".formatted(d);
    }

    static String signed(double d) {
        return (d >= 0 ? "+" : "") + "%.3f".formatted(d);
    }
}
