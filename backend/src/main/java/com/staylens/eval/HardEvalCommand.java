package com.staylens.eval;

import com.staylens.ai.ChatClient;
import com.staylens.eval.EvalFiles.Judgment;
import com.staylens.eval.EvalFiles.Qrels;
import com.staylens.search.HybridSearchService;
import com.staylens.search.SearchMode;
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
 * {@code hard}: a second, harder search benchmark ({@code data/eval/queries_hard.json}).
 *
 * <p>The main 60 queries are broad ("free parking"), so many listings satisfy them and every mode
 * scores near the ceiling. These 40 were written to separate the modes: <i>paraphrase</i> queries
 * share few words with the reviews that answer them, <i>exact</i> queries name specific places that
 * an embedding blurs, and <i>mixed</i> queries need both. The queries were written and fixed before
 * any search was run on them, and nothing is tuned on them: each mode runs with the settings
 * {@code tune} chose on the main set's dev split. Pooling, judge and rubric are the same as
 * {@code judge}. Writes {@code qrels_hard.json}, {@code qrels_hard_handcheck.md} and
 * {@code hard-report.md} (all under {@code data/eval/}).
 */
@Component
public class HardEvalCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HardEvalCommand.class);
    static final int K = 10;

    public record HardQuery(String id, String category, String query) {}

    private final HybridSearchService search;
    private final JudgeCommand judge;
    private final Judges judges;

    public HardEvalCommand(HybridSearchService search, JudgeCommand judge, Judges judges) {
        this.search = search;
        this.judge = judge;
        this.judges = judges;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (args.getNonOptionArgs().isEmpty() || !args.getNonOptionArgs().getFirst().equals("hard")) return;
        long t0 = System.currentTimeMillis();
        List<HardQuery> queries = EvalFiles.readList("queries_hard.json", HardQuery.class);
        Map<String, String> text = new HashMap<>();
        queries.forEach(q -> text.put(q.id(), q.query()));

        // 1. Rank with each mode's production settings.
        Map<SearchMode, Map<String, List<Long>>> runs = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            Map<String, List<Long>> run = new LinkedHashMap<>();
            for (HardQuery q : queries) run.put(q.id(), search.rankListings(q.query(), m, K));
            runs.put(m, run);
        }

        // 2. Judge the pooled top-10s (resumable).
        Map<String, Judgment> judged = new ConcurrentHashMap<>();
        if (EvalFiles.exists("qrels_hard.json")) {
            EvalFiles.read("qrels_hard.json", Qrels.class).judgments()
                    .forEach(j -> judged.put(JudgeCommand.key(j.queryId(), j.listingId()), j));
        }
        Set<String> pool = new LinkedHashSet<>();
        for (HardQuery q : queries) for (SearchMode m : SearchMode.values()) {
            for (long id : runs.get(m).get(q.id())) pool.add(JudgeCommand.key(q.id(), id));
        }
        List<String> todo = pool.stream().filter(k -> !judged.containsKey(k)).toList();
        log.info("hard: {} pooled pairs, {} to judge", pool.size(), todo.size());
        gradeAll(todo, text, judges.client(judges.relevanceModel()), judged);
        List<Judgment> judgments = pool.stream().map(judged::get).filter(java.util.Objects::nonNull).toList();

        // 3. Second judge on a seeded 20% sample.
        List<Judgment> sample = new ArrayList<>(judgments);
        Collections.shuffle(sample, new Random(42));
        sample = sample.subList(0, (int) Math.ceil(sample.size() * 0.2));
        Map<String, Judgment> second = new ConcurrentHashMap<>();
        gradeAll(sample.stream().map(j -> JudgeCommand.key(j.queryId(), j.listingId())).toList(), text,
                judges.client(judges.secondModel()), second);
        int n = 0, exact = 0, binary = 0;
        int[] r1 = new int[sample.size()], r2 = new int[sample.size()];
        StringBuilder sheet = new StringBuilder("""
                # Hard-query relevance judgments: hand-check sheet

                A seeded 20%% sample of `qrels_hard.json`, graded by the primary judge (%s) and independently by a
                second judge (%s). Fill the **Human** column with 0/1/2.

                | # | Query | Listing | Primary | Second | Human | Primary's reason |
                |---|---|---|---|---|---|---|
                """.formatted(judges.relevanceModel(), judges.secondModel()));
        for (Judgment j : sample) {
            Judgment s = second.get(JudgeCommand.key(j.queryId(), j.listingId()));
            if (s == null) continue;
            r1[n] = j.grade();
            r2[n] = s.grade();
            if (j.grade() == s.grade()) exact++;
            if ((j.grade() > 0) == (s.grade() > 0)) binary++;
            n++;
            sheet.append("| %d | %s | %d | %d | %d |   | %s |%n".formatted(n, text.get(j.queryId()).replace("|", "/"),
                    j.listingId(), j.grade(), s.grade(), j.reason().replace("|", "/")));
        }
        double kappa = Metrics.cohensKappa(java.util.Arrays.copyOf(r1, n), java.util.Arrays.copyOf(r2, n), 2);
        Files.writeString(EvalFiles.dir().resolve("qrels_hard_handcheck.md"), sheet.toString());
        var meta = new Qrels.Meta(judges.relevanceModel(), Judges.RELEVANCE_RUBRIC, queries.size(), judgments.size(),
                "top-" + K + " union of fts, vector, hybrid (production settings); unjudged = 0",
                new Qrels.SecondJudge(judges.secondModel(), n, 0.2, n == 0 ? 0 : (double) exact / n,
                        n == 0 ? 0 : (double) binary / n, kappa,
                        "Independent LLM re-grade of a seeded sample. Not a human check: see qrels_hard_handcheck.md."));
        EvalFiles.write("qrels_hard.json", new Qrels(meta, judgments));

        // 4. Score.
        Map<String, Map<Long, Integer>> grades = new HashMap<>();
        judgments.forEach(j -> grades.computeIfAbsent(j.queryId(), k -> new HashMap<>()).put(j.listingId(), j.grade()));
        Map<SearchMode, double[]> nd = new EnumMap<>(SearchMode.class);
        Map<SearchMode, double[]> rr = new EnumMap<>(SearchMode.class);
        for (SearchMode m : SearchMode.values()) {
            double[] a = new double[queries.size()], b = new double[queries.size()];
            for (int i = 0; i < queries.size(); i++) {
                HardQuery q = queries.get(i);
                Map<Long, Integer> g = grades.getOrDefault(q.id(), Map.of());
                a[i] = Metrics.ndcgAtK(runs.get(m).get(q.id()), g, K);
                b[i] = Metrics.reciprocalRank(runs.get(m).get(q.id()), g, 2);
            }
            nd.put(m, a);
            rr.put(m, b);
        }
        long g0 = judgments.stream().filter(j -> j.grade() == 0).count();
        long g1 = judgments.stream().filter(j -> j.grade() == 1).count();
        long g2 = judgments.stream().filter(j -> j.grade() == 2).count();
        String report = report(queries, nd, rr, judgments.size(), g0, g1, g2, n, exact, binary, kappa,
                (System.currentTimeMillis() - t0) / 1000);
        Files.writeString(EvalFiles.dir().resolve("hard-report.md"), report);
        log.info("hard: nDCG@10 hybrid {} fts {} vector {}", TuneCommand.f3(Metrics.mean(nd.get(SearchMode.HYBRID))),
                TuneCommand.f3(Metrics.mean(nd.get(SearchMode.FTS))), TuneCommand.f3(Metrics.mean(nd.get(SearchMode.VECTOR))));
    }

    private void gradeAll(List<String> keys, Map<String, String> text, ChatClient chat, Map<String, Judgment> out)
            throws Exception {
        Semaphore permits = new Semaphore(12);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (String key : keys) {
                String qid = key.substring(0, key.indexOf('#'));
                long id = Long.parseLong(key.substring(key.indexOf('#') + 1));
                fs.add(pool.submit(() -> {
                    permits.acquireUninterruptibly();
                    try {
                        Judgment j = judge.grade(chat, qid, text.get(qid), id);
                        if (j != null) out.put(key, j);
                    } finally {
                        permits.release();
                    }
                }));
            }
            for (Future<?> f : fs) f.get();
        }
    }

    private static String report(List<HardQuery> qs, Map<SearchMode, double[]> nd, Map<SearchMode, double[]> rr,
                                 int judgments, long g0, long g1, long g2, int n, int exact, int binary,
                                 double kappa, long secs) {
        SearchMode H = SearchMode.HYBRID, F = SearchMode.FTS, V = SearchMode.VECTOR;
        StringBuilder b = new StringBuilder("# StayLens hard-query benchmark\n\n");
        b.append("Generated %s in %d s with:\n\n```\nmvn -f backend spring-boot:run -Dspring-boot.run.arguments=hard\n```\n\n"
                .formatted(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES), secs));
        b.append("""
                **What this is.** 40 queries (`data/eval/queries_hard.json`) written to separate the modes, \
                because the main 60 are broad enough that every mode scores near the ceiling. *Paraphrase* (14) \
                queries share few words with the reviews that answer them; *exact* (13) name specific places \
                (each mentioned in reviews of at least 3 listings); *mixed* (13) need both. The queries were \
                written and fixed before any search ran on them, and nothing was tuned on them: every mode uses \
                the settings `tune` chose on the main set. They were written by the developer knowing what \
                hybrid search is meant to be good at, so read this as a stress test, not a random sample of \
                real traffic.

                **Judgments.** Top-10 of all three modes pooled, graded 0/1/2 by the same judge and rubric as \
                the main set: %d pairs (0: %d, 1: %d, 2: %d). A second judge re-graded a seeded 20%% sample \
                (%d pairs): exact agreement %s, relevant/not-relevant %s, Cohen's κ = %s.

                """.formatted(judgments, g0, g1, g2, n, pct(exact, n), pct(binary, n), "%.3f".formatted(kappa)));

        b.append("## Results\n\n| Queries | n | hybrid | FTS | vector | hybrid − FTS (p) | hybrid − vector (p) |\n|---|---|---|---|---|---|---|\n");
        List<String> cats = new ArrayList<>(List.of("all"));
        qs.stream().map(HardQuery::category).distinct().forEach(cats::add);
        for (String c : cats) {
            int[] idx = java.util.stream.IntStream.range(0, qs.size())
                    .filter(i -> c.equals("all") || qs.get(i).category().equals(c)).toArray();
            double[] h = pick(nd.get(H), idx), f = pick(nd.get(F), idx), v = pick(nd.get(V), idx);
            b.append("| %s | %d | %s | %s | %s | %s (%s) | %s (%s) |%n".formatted(c, idx.length,
                    f3(Metrics.mean(h)), f3(Metrics.mean(f)), f3(Metrics.mean(v)),
                    signed(Metrics.mean(h) - Metrics.mean(f)), f4(Metrics.pairedRandomizationP(h, f, 20_000, 1)),
                    signed(Metrics.mean(h) - Metrics.mean(v)), f4(Metrics.pairedRandomizationP(h, v, 20_000, 1))));
        }
        b.append("\nnDCG@10; p = two-sided paired randomization test, 20,000 permutations.\n\n");
        b.append("MRR (first grade-2 listing): hybrid %s, FTS %s, vector %s.\n\n".formatted(
                f3(Metrics.mean(rr.get(H))), f3(Metrics.mean(rr.get(F))), f3(Metrics.mean(rr.get(V)))));
        b.append("Per query, hybrid vs FTS: %s (wins / ties / losses); hybrid vs vector: %s.\n\n"
                .formatted(wtl(nd.get(H), nd.get(F)), wtl(nd.get(H), nd.get(V))));
        b.append("## Per query\n\n| id | category | query | hybrid | FTS | vector |\n|---|---|---|---|---|---|\n");
        for (int i = 0; i < qs.size(); i++) {
            HardQuery q = qs.get(i);
            b.append("| %s | %s | %s | %s | %s | %s |%n".formatted(q.id(), q.category(), q.query(),
                    f3(nd.get(H)[i]), f3(nd.get(F)[i]), f3(nd.get(V)[i])));
        }
        return b.toString();
    }

    private static double[] pick(double[] xs, int[] idx) {
        double[] out = new double[idx.length];
        for (int i = 0; i < idx.length; i++) out[i] = xs[idx[i]];
        return out;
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

    private static String pct(int a, int n) {
        return n == 0 ? "-" : "%.1f%%".formatted(100.0 * a / n);
    }

    private static String f3(double d) {
        return "%.3f".formatted(d);
    }

    private static String f4(double d) {
        return "%.4f".formatted(d);
    }

    private static String signed(double d) {
        return (d >= 0 ? "+" : "") + "%.3f".formatted(d);
    }
}
