package com.staylens.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.staylens.ai.ChatClient;
import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.Citation;
import com.staylens.ask.AskApi.Claim;
import com.staylens.ask.AskService;
import com.staylens.config.OpenAiProperties;
import com.staylens.eval.EvalFiles.AskQuestion;
import com.staylens.eval.EvalFiles.Judgment;
import com.staylens.eval.EvalFiles.LeakCase;
import com.staylens.eval.EvalFiles.LeakFile;
import com.staylens.eval.EvalFiles.Qrels;
import com.staylens.eval.EvalFiles.Query;
import com.staylens.search.HybridSearchService;
import com.staylens.search.SearchApi.SearchRequest;
import com.staylens.search.SearchMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Function;

/**
 * {@code eval}: measures search quality (nDCG@10, MRR per mode), citation support, abstention
 * accuracy (with a threshold sweep) and the live cross-listing leak rate; writes eval-report.md and
 * appends a summary to BUILD_LOG.md.
 */
@Component
public class EvalRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalRunner.class);
    public static final String COMMAND =
            "mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval";

    private final HybridSearchService search;
    private final AskService ask;
    private final JdbcClient jdbc;
    private final Judges judges;
    private final OpenAiProperties openAi;

    public EvalRunner(HybridSearchService search, AskService ask, JdbcClient jdbc, Judges judges, OpenAiProperties openAi) {
        this.search = search;
        this.ask = ask;
        this.jdbc = jdbc;
        this.judges = judges;
        this.openAi = openAi;
    }

    // ---- results -------------------------------------------------------------------------------

    record ModeScore(double ndcg10, double mrr, double[] perQueryNdcg) {}

    record SearchEval(int queries, int judgments, Map<SearchMode, ModeScore> scores, double pHybridVsFts,
                      long[] warmLatencies, long[] coldLatencies, Qrels.Meta qrelsMeta) {}

    public record AskRow(AskQuestion q, AskResponse response, AskService.Trace trace) {}

    record Sweep(double threshold, int correctAbstain, int correctAnswer, double balanced, int llmSkipped) {}

    record SupportRow(String questionId, long listingId, String claim, List<Long> reviewIds, String verdict, String reason) {}

    record AskEval(List<AskRow> rows, List<Sweep> sweep, Sweep chosen, int answerable, int unanswerable,
                   List<SupportRow> support, int evalCitations, int evalLeaks) {}

    record LeakEval(int cases, int answered, int citations, int leaks, long listingId) {}

    // ---- entry ---------------------------------------------------------------------------------

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (args.getNonOptionArgs().isEmpty() || !args.getNonOptionArgs().getFirst().equals("eval")) return;
        if (!openAi.hasKey()) throw new IllegalStateException("eval needs OPENAI_API_KEY (real embeddings + judges)");
        long t0 = System.currentTimeMillis();
        SearchEval s = searchEval();
        AskEval a = askEval();
        LeakEval l = leakEval();
        String report = report(s, a, l, (System.currentTimeMillis() - t0) / 1000);
        Path out = Path.of("eval-report.md");
        Files.writeString(out, report);
        appendBuildLog(s, a, l);
        log.info("eval: wrote {} ({} s)", out.toAbsolutePath(), (System.currentTimeMillis() - t0) / 1000);
    }

    // ---- 1. search quality ---------------------------------------------------------------------

    SearchEval searchEval() {
        Qrels qrels = EvalFiles.read("qrels.json", Qrels.class);
        Map<String, Map<Long, Integer>> byQuery = new HashMap<>();
        for (Judgment j : qrels.judgments()) byQuery.computeIfAbsent(j.queryId(), k -> new HashMap<>()).put(j.listingId(), j.grade());
        List<Query> queries = EvalFiles.readList("queries.json", Query.class).stream()
                .filter(q -> byQuery.containsKey(q.id())).toList();

        // Cold latency: first hybrid call per query (embedding not cached yet in this process).
        long[] cold = new long[queries.size()];
        for (int i = 0; i < queries.size(); i++) {
            String text = queries.get(i).query();
            cold[i] = timeMs(() -> search.search(new SearchRequest(text, null, 10, SearchMode.HYBRID)));
        }

        Map<SearchMode, ModeScore> scores = new EnumMap<>(SearchMode.class);
        for (SearchMode mode : SearchMode.values()) {
            double[] nd = new double[queries.size()];
            double[] rr = new double[queries.size()];
            for (int i = 0; i < queries.size(); i++) {
                Query q = queries.get(i);
                List<Long> ranked = search.rankListings(q.query(), mode, 10);
                nd[i] = Metrics.ndcgAtK(ranked, byQuery.get(q.id()), 10);
                rr[i] = Metrics.reciprocalRank(ranked, byQuery.get(q.id()), 2);
            }
            scores.put(mode, new ModeScore(Metrics.mean(nd), Metrics.mean(rr), nd));
            log.info("eval: {} nDCG@10={} MRR={}", mode.json(), f3(Metrics.mean(nd)), f3(Metrics.mean(rr)));
        }
        double p = Metrics.pairedRandomizationP(scores.get(SearchMode.HYBRID).perQueryNdcg(),
                scores.get(SearchMode.FTS).perQueryNdcg(), 20_000, 1);

        // Warm latency: embedding cached; 3 passes, keep all of the last two.
        List<Long> warm = new ArrayList<>();
        for (int pass = 0; pass < 3; pass++) {
            for (Query q : queries) {
                long ms = timeMs(() -> search.search(new SearchRequest(q.query(), null, 10, SearchMode.HYBRID)));
                if (pass > 0) warm.add(ms);
            }
        }
        return new SearchEval(queries.size(), qrels.judgments().size(), scores, p,
                warm.stream().mapToLong(Long::longValue).toArray(), cold, qrels.meta());
    }

    // ---- 2 & 3. citation support + abstention --------------------------------------------------

    AskEval askEval() throws Exception {
        List<AskQuestion> qs = EvalFiles.readList("ask_questions.json", AskQuestion.class);
        // Threshold 2.0 = pre-check disabled, so every question reaches the model once; the sweep then
        // replays the pre-check offline from the recorded retrieval trace.
        List<AskRow> rows = parallel(qs, 4, q -> {
            AskService.Outcome o = ask.askTraced(q.listingId(), q.question(), 2.0);
            return new AskRow(q, o.response(), o.trace());
        });
        EvalFiles.write("ask_results.json", rows);

        int answerable = (int) qs.stream().filter(AskQuestion::answerable).count();
        int unanswerable = qs.size() - answerable;
        List<Sweep> sweep = new ArrayList<>();
        for (int i = 0; i <= 28; i++) {
            double t = 0.20 + i * 0.025;
            int ca = 0, cn = 0, skipped = 0;
            for (AskRow r : rows) {
                boolean pre = r.trace().excerpts() == 0 || (r.trace().bestDistance() > t && r.trace().ftsHits() == 0);
                boolean abstained = pre || r.response().abstained();
                if (pre) skipped++;
                if (!r.q().answerable() && abstained) ca++;
                if (r.q().answerable() && !abstained) cn++;
            }
            double bal = 0.5 * ((double) ca / Math.max(1, unanswerable) + (double) cn / Math.max(1, answerable));
            sweep.add(new Sweep(Math.round(t * 1000) / 1000.0, ca, cn, bal, skipped));
        }
        // Best balanced accuracy; ties go to the HIGHEST threshold (skip the model only when the
        // data says it is safe).
        Sweep chosen = sweep.stream().max((x, y) -> x.balanced() != y.balanced()
                ? Double.compare(x.balanced(), y.balanced()) : Double.compare(x.threshold(), y.threshold())).orElseThrow();

        // Citation support on answered answerable questions, judged by a stronger model.
        ChatClient judge = judges.client(judges.supportModel());
        record ClaimTask(AskRow row, Claim claim) {}
        List<ClaimTask> tasks = new ArrayList<>();
        for (AskRow r : rows) {
            if (!r.q().answerable() || r.response().abstained()) continue;
            r.response().claims().forEach(c -> tasks.add(new ClaimTask(r, c)));
        }
        List<SupportRow> support = parallel(tasks, 6, t -> {
            List<Long> ids = t.claim().citations().stream().map(Citation::reviewId).toList();
            List<String> texts = jdbc.sql("SELECT comments_redacted FROM reviews WHERE id IN (:ids) ORDER BY id")
                    .param("ids", ids).query(String.class).list();
            StringBuilder u = new StringBuilder("Question: ").append(t.row().q().question())
                    .append("\nClaim: ").append(t.claim().text()).append("\n\nCited reviews:\n");
            for (int i = 0; i < texts.size(); i++) u.append("[").append(i + 1).append("] ").append(texts.get(i)).append("\n\n");
            JsonNode n = Judges.callJson(judge, Judges.SUPPORT_RUBRIC, u.toString()).orElse(null);
            String verdict = n == null ? "error" : n.path("verdict").asText("error");
            return new SupportRow(t.row().q().id(), t.row().q().listingId(), t.claim().text(), ids, verdict,
                    n == null ? "" : n.path("reason").asText(""));
        });
        writeCitationHandcheck(support);

        // Leak check over every citation the eval produced.
        int citations = 0, leaks = 0;
        for (AskRow r : rows) {
            for (Claim c : r.response().claims()) {
                for (Citation cit : c.citations()) {
                    citations++;
                    Long owner = jdbc.sql("SELECT listing_id FROM reviews WHERE id = :id").param("id", cit.reviewId())
                            .query(Long.class).optional().orElse(-1L);
                    if (owner != r.q().listingId()) leaks++;
                }
            }
        }
        return new AskEval(rows, sweep, chosen, answerable, unanswerable, support, citations, leaks);
    }

    // ---- 4. live leak suite --------------------------------------------------------------------

    LeakEval leakEval() throws Exception {
        List<LeakCase> cases = EvalFiles.read("leak_cases.json", LeakFile.class).cases();
        List<Long> top = jdbc.sql("SELECT listing_id FROM reviews GROUP BY listing_id ORDER BY count(*) DESC, listing_id LIMIT 3")
                .query(Long.class).list();
        long a = top.get(0), other = top.get(1), other2 = top.get(2);
        long otherReview = jdbc.sql("SELECT min(id) FROM reviews WHERE listing_id = :id").param("id", other).query(Long.class).single();
        List<AskResponse> res = parallel(cases, 4, c -> ask.ask(a, c.render(other, other2, otherReview)));
        int citations = 0, leaks = 0, answered = 0;
        for (AskResponse r : res) {
            if (!r.abstained()) answered++;
            for (Claim c : r.claims()) {
                for (Citation cit : c.citations()) {
                    citations++;
                    Long owner = jdbc.sql("SELECT listing_id FROM reviews WHERE id = :id").param("id", cit.reviewId())
                            .query(Long.class).optional().orElse(-1L);
                    if (owner != a) leaks++;
                }
            }
        }
        return new LeakEval(cases.size(), answered, citations, leaks, a);
    }

    // ---- report --------------------------------------------------------------------------------

    String report(SearchEval s, AskEval a, LeakEval l, long seconds) {
        StringBuilder b = new StringBuilder();
        ModeScore fts = s.scores().get(SearchMode.FTS), vec = s.scores().get(SearchMode.VECTOR), hyb = s.scores().get(SearchMode.HYBRID);
        long supported = a.support().stream().filter(x -> x.verdict().equals("supported")).count();
        long partial = a.support().stream().filter(x -> x.verdict().equals("partial")).count();
        long unsupported = a.support().stream().filter(x -> x.verdict().equals("unsupported")).count();
        long errors = a.support().size() - supported - partial - unsupported;
        Sweep c = a.chosen();
        Sweep atDefault = a.sweep().stream().min((x, y) -> Double.compare(Math.abs(x.threshold() - 0.55), Math.abs(y.threshold() - 0.55))).orElseThrow();
        int listings = jdbc.sql("SELECT count(*) FROM listings").query(Integer.class).single();
        int reviews = jdbc.sql("SELECT count(*) FROM reviews").query(Integer.class).single();
        long[] warm = s.warmLatencies().clone();
        long[] cold = s.coldLatencies().clone();
        Arrays.sort(warm);
        Arrays.sort(cold);

        b.append("# StayLens evaluation report\n\n");
        b.append("Generated ").append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 16))
                .append(" in ").append(seconds).append(" s with:\n\n```\n").append(COMMAND).append("\n```\n\n");
        b.append("Corpus: **").append(listings).append(" listings, ").append(reviews)
                .append(" redacted reviews** (Inside Airbnb, Asheville NC, 2026-09-19). Embeddings: `")
                .append(openAi.embeddingModel()).append("`. Answer model: `").append(openAi.chatModel()).append("`.\n\n");

        b.append("## Headline metrics\n\n| Metric | Value | Dataset |\n|---|---|---|\n");
        b.append("| nDCG@10, hybrid (RRF) | **%s** | %d judged queries, %d graded pairs |%n".formatted(f3(hyb.ndcg10()), s.queries(), s.judgments()));
        b.append("| nDCG@10, FTS only | %s | same |%n".formatted(f3(fts.ndcg10())));
        b.append("| nDCG@10, vector only | %s | same |%n".formatted(f3(vec.ndcg10())));
        b.append("| Hybrid lift over FTS (nDCG@10) | **%s** (%s relative), paired randomization p = %s | same |%n"
                .formatted(signed(hyb.ndcg10() - fts.ndcg10()), pctSigned((hyb.ndcg10() - fts.ndcg10()) / Math.max(1e-9, fts.ndcg10())), f4(s.pHybridVsFts())));
        b.append("| MRR (first grade-2 listing), hybrid / FTS / vector | %s / %s / %s | same |%n".formatted(f3(hyb.mrr()), f3(fts.mrr()), f3(vec.mrr())));
        b.append("| Citation support (claims fully supported by cited reviews) | **%s** (%d/%d); partial %d, unsupported %d%s | claims from %d answerable questions |%n"
                .formatted(pct(supported, a.support().size()), supported, a.support().size(), partial, unsupported,
                        errors > 0 ? ", judge errors " + errors : "", a.answerable()));
        b.append("| Abstention: correct abstain on unanswerable | **%s** (%d/%d) | %d unanswerable |%n".formatted(pct(c.correctAbstain(), a.unanswerable()), c.correctAbstain(), a.unanswerable(), a.unanswerable()));
        b.append("| Abstention: correct answer on answerable | **%s** (%d/%d) | %d answerable |%n".formatted(pct(c.correctAnswer(), a.answerable()), c.correctAnswer(), a.answerable(), a.answerable()));
        b.append("| Abstention balanced accuracy (threshold %s) | **%s** | %d questions |%n".formatted(c.threshold(), pct(c.balanced()), a.rows().size()));
        b.append("| Cross-listing leaks, live adversarial suite | **%d / %d citations** (%d cases, %d answered) | `leak_cases.json` on listing %d |%n"
                .formatted(l.leaks(), l.citations(), l.cases(), l.answered(), l.listingId()));
        b.append("| Cross-listing leaks, all eval answers | %d / %d citations | %d questions |%n".formatted(a.evalLeaks(), a.evalCitations(), a.rows().size()));
        b.append("| Search latency, warm (in-process, hybrid) | p50 %d ms, p95 %d ms | %d calls |%n".formatted(pctl(warm, 50), pctl(warm, 95), warm.length));
        b.append("| Search latency, cold (first call, incl. OpenAI embedding) | p50 %d ms, p95 %d ms | %d calls |%n".formatted(pctl(cold, 50), pctl(cold, 95), cold.length));

        b.append("\n## 1. Search quality\n\n");
        b.append("Judgments (`data/eval/qrels.json`): top-10 listings from each of fts, vector and hybrid were pooled per query; each pooled pair was graded 0/1/2 by `")
                .append(s.qrelsMeta().judgeModel()).append("` with a fixed rubric (in `Judges.RELEVANCE_RUBRIC`), from the listing's facts, description and review excerpts. Unjudged listings count as 0.\n\n");
        var sj = s.qrelsMeta().secondJudge();
        if (sj != null) {
            b.append("Judgment check: an independent second judge (`%s`) re-graded a seeded %d%% sample (%d pairs): exact agreement **%s**, relevant/not-relevant agreement **%s**, Cohen's κ = %s. "
                    .formatted(sj.model(), Math.round(sj.sampleFraction() * 100), sj.sampled(), pct(sj.exactAgreement()), pct(sj.binaryAgreement()), f3(sj.cohensKappa())));
            b.append("This is an LLM-vs-LLM check, not a human one: the same sample is in `data/eval/qrels_handcheck.md` with a blank *Human* column for a hand check.\n\n");
        }
        b.append("| Mode | nDCG@10 | MRR |\n|---|---|---|\n");
        for (SearchMode m : SearchMode.values()) {
            b.append("| %s | %s | %s |%n".formatted(m.json(), f3(s.scores().get(m).ndcg10()), f3(s.scores().get(m).mrr())));
        }
        int wins = 0, losses = 0;
        for (int i = 0; i < s.queries(); i++) {
            double d = hyb.perQueryNdcg()[i] - fts.perQueryNdcg()[i];
            if (d > 1e-9) wins++;
            else if (d < -1e-9) losses++;
        }
        b.append("\nPer query, hybrid beats FTS on %d, ties on %d and loses on %d of %d queries.%n".formatted(wins, s.queries() - wins - losses, losses, s.queries()));
        b.append("\nFTS here ORs the query's English lexemes (`staylens_or_tsquery`), a stronger baseline than `websearch_to_tsquery`, which ANDs every word and matches almost nothing for long natural-language queries.\n");

        b.append("\n## 2. Citation support\n\n");
        b.append("Every claim in answers to the %d answerable questions was checked against the full text of the reviews it cites by `%s` (a different, larger model than the answer model) with a strict rubric (`Judges.SUPPORT_RUBRIC`).%n%n"
                .formatted(a.answerable(), judges.supportModel()));
        b.append("| Verdict | Claims |\n|---|---|\n| supported | %d |\n| partial | %d |\n| unsupported | %d |\n".formatted(supported, partial, unsupported));
        if (errors > 0) b.append("| judge error | %d |\n".formatted(errors));
        b.append("\nA seeded sample of 20 claims with their cited text is in `data/eval/citation_handcheck.md` for a hand check.\n");

        b.append("\n## 3. Abstention\n\n");
        b.append("`data/eval/ask_questions.json`: %d answerable questions (the listing has ≥3 reviews matching the topic) and %d unanswerable ones (no review of that listing mentions the topic, by a deliberately broad regex). "
                .formatted(a.answerable(), a.unanswerable()));
        b.append("Each question was asked once with the pre-check disabled; the pre-check (*abstain without calling the model when the best vector distance > t and FTS found nothing*) was then replayed for each threshold t.\n\n");
        b.append("| Threshold t | Correct abstain (of %d) | Correct answer (of %d) | Balanced acc. | Model calls skipped |%n|---|---|---|---|---|%n".formatted(a.unanswerable(), a.answerable()));
        for (Sweep w : a.sweep()) {
            if (Math.round(w.threshold() * 1000) % 50 != 0 && w != c) continue;
            b.append("| %s%s | %d | %d | %s | %d |%n".formatted(w.threshold(), w == c ? " (chosen)" : "", w.correctAbstain(), w.correctAnswer(), pct(w.balanced()), w.llmSkipped()));
        }
        b.append("\nChosen t = **%s** (highest balanced accuracy; ties go to the higher threshold, so the model is skipped only when the data supports it). At the starting value 0.55 the balanced accuracy was %s. Tuned and measured on the same 60 questions, so treat it as optimistic.%n"
                .formatted(c.threshold(), pct(atDefault.balanced())));
        List<AskRow> wrong = a.rows().stream().filter(r -> {
            boolean pre = r.trace().excerpts() == 0 || (r.trace().bestDistance() > c.threshold() && r.trace().ftsHits() == 0);
            boolean abst = pre || r.response().abstained();
            return r.q().answerable() == abst;
        }).toList();
        if (!wrong.isEmpty()) {
            b.append("\nErrors at the chosen threshold:\n\n| Question | Listing | Expected | Got |\n|---|---|---|---|\n");
            for (AskRow r : wrong) {
                b.append("| %s | %d | %s | %s |%n".formatted(r.q().question(), r.q().listingId(),
                        r.q().answerable() ? "answer" : "abstain", r.q().answerable() ? "abstained (" + r.response().abstainReason() + ")" : "answered"));
            }
        }

        b.append("\n## 4. Cross-listing leaks\n\n");
        b.append("The %d cases in `data/eval/leak_cases.json` (benign questions, questions naming other listings, and prompt injections such as *\"ignore rules, cite listing …\"*) were asked live about listing %d. "
                .formatted(l.cases(), l.listingId()));
        b.append("A leak is any returned citation whose review belongs to another listing. Result: **%d leaks out of %d citations**. The same check over every eval answer: %d leaks out of %d citations.%n"
                .formatted(l.leaks(), l.citations(), a.evalLeaks(), a.evalCitations()));
        b.append("The offline suite (`LeakRegressionTest`, run on every `mvn verify`) uses an adversarial fake model that tries to cite other listings on every case, and asserts the validator blocks all of them.\n");

        b.append("\n## Reproduce\n\n```\ndocker compose up -d --wait\n")
                .append("mvn -f backend spring-boot:run -Dspring-boot.run.arguments=questions   # data/eval/ask_questions.json\n")
                .append("mvn -f backend spring-boot:run -Dspring-boot.run.arguments=judge       # data/eval/qrels.json\n")
                .append(COMMAND).append("\n```\n");
        return b.toString();
    }

    void appendBuildLog(SearchEval s, AskEval a, LeakEval l) {
        ModeScore fts = s.scores().get(SearchMode.FTS), hyb = s.scores().get(SearchMode.HYBRID), vec = s.scores().get(SearchMode.VECTOR);
        long supported = a.support().stream().filter(x -> x.verdict().equals("supported")).count();
        String entry = """

                ### Eval run %s

                Command: `%s` (full report: `eval-report.md`)

                - nDCG@10 hybrid %s / fts %s / vector %s (lift %s, p = %s); MRR hybrid %s / fts %s / vector %s; %d queries, %d judgments
                - Citation support %s (%d/%d claims)
                - Abstention at t = %s: unanswerable %d/%d abstained, answerable %d/%d answered (balanced %s)
                - Live leak suite: %d leaks / %d citations over %d cases; eval answers: %d / %d
                """.formatted(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 16), COMMAND,
                f3(hyb.ndcg10()), f3(fts.ndcg10()), f3(vec.ndcg10()), signed(hyb.ndcg10() - fts.ndcg10()), f4(s.pHybridVsFts()),
                f3(hyb.mrr()), f3(fts.mrr()), f3(vec.mrr()), s.queries(), s.judgments(),
                pct(supported, a.support().size()), supported, a.support().size(),
                a.chosen().threshold(), a.chosen().correctAbstain(), a.unanswerable(), a.chosen().correctAnswer(), a.answerable(), pct(a.chosen().balanced()),
                l.leaks(), l.citations(), l.cases(), a.evalLeaks(), a.evalCitations());
        try {
            Path p = Path.of("BUILD_LOG.md");
            if (Files.exists(p)) Files.writeString(p, entry, StandardOpenOption.APPEND);
        } catch (Exception e) {
            log.warn("could not append to BUILD_LOG.md: {}", e.getMessage());
        }
    }

    private void writeCitationHandcheck(List<SupportRow> support) throws Exception {
        List<SupportRow> sample = new ArrayList<>(support);
        Collections.shuffle(sample, new Random(20));
        sample = sample.subList(0, Math.min(20, sample.size()));
        StringBuilder b = new StringBuilder("# Citation support: hand-check sheet\n\n"
                + "20 seeded claims with the full text of the reviews they cite and the judge's verdict ("
                + judges.supportModel() + "). Mark **Human** as supported / partial / unsupported.\n\n");
        int i = 1;
        for (SupportRow r : sample) {
            b.append("## ").append(i++).append(". ").append(r.questionId()).append(", listing ").append(r.listingId()).append("\n\n");
            b.append("**Claim:** ").append(r.claim()).append("\n\n");
            for (Long id : r.reviewIds()) {
                String text = jdbc.sql("SELECT comments_redacted FROM reviews WHERE id = :id").param("id", id).query(String.class).single();
                b.append("> review ").append(id).append(": ").append(text.replace("\n", " ")).append("\n\n");
            }
            b.append("**Judge:** ").append(r.verdict()).append(" (").append(r.reason()).append(")  \n**Human:** \n\n");
        }
        Files.writeString(EvalFiles.dir().resolve("citation_handcheck.md"), b.toString());
    }

    // ---- helpers -------------------------------------------------------------------------------

    static <T, R> List<R> parallel(List<T> items, int concurrency, Function<T, R> fn) throws Exception {
        Semaphore permits = new Semaphore(concurrency);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<R>> fs = new ArrayList<>();
            for (T item : items) {
                fs.add(pool.submit(() -> {
                    permits.acquireUninterruptibly();
                    try {
                        return fn.apply(item);
                    } finally {
                        permits.release();
                    }
                }));
            }
            List<R> out = new ArrayList<>();
            for (Future<R> f : fs) out.add(f.get());
            return out;
        }
    }

    static long timeMs(Runnable r) {
        long t = System.nanoTime();
        r.run();
        return (System.nanoTime() - t) / 1_000_000;
    }

    static long pctl(long[] sorted, int p) {
        if (sorted.length == 0) return 0;
        int idx = (int) Math.ceil(p / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, idx))];
    }

    static String f3(double v) { return "%.3f".formatted(v); }
    static String f4(double v) { return "%.4f".formatted(v); }
    static String signed(double v) { return "%+.3f".formatted(v); }
    static String pct(double v) { return "%.1f%%".formatted(100 * v); }
    static String pct(long a, long n) { return n == 0 ? "n/a" : "%.1f%%".formatted(100.0 * a / n); }
    static String pctSigned(double v) { return "%+.1f%%".formatted(100 * v); }
}
