package com.staylens.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.staylens.ai.ChatClient;
import com.staylens.eval.EvalFiles.Judgment;
import com.staylens.eval.EvalFiles.Qrels;
import com.staylens.eval.EvalFiles.Query;
import com.staylens.listing.ListingRepository;
import com.staylens.listing.ListingRepository.ListingRow;
import com.staylens.search.HybridSearchRepository;
import com.staylens.search.HybridSearchRepository.RankedReview;
import com.staylens.search.HybridSearchRepository.Scope;
import com.staylens.search.HybridSearchService;
import com.staylens.search.QueryEmbedder;
import com.staylens.search.SearchMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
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
 * {@code judge}: builds data/eval/qrels.json.
 * <ol>
 *   <li>Pool the top 10 listings from fts, vector and hybrid for each query (standard TREC pooling).</li>
 *   <li>Grade each (query, listing) 0/1/2 with an LLM and a fixed rubric, using the listing facts and
 *       review excerpts (the listing's own top-10 query-relevant reviews plus its 5 newest).</li>
 *   <li>Regrade a seeded 20% sample with a different, stronger model and record agreement.</li>
 *   <li>Write data/eval/qrels_handcheck.md so a person can hand-check that sample.</li>
 * </ol>
 * Resumable: judgments already in qrels.json are kept.
 */
@Component
public class JudgeCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(JudgeCommand.class);
    static final int POOL_DEPTH = 10;
    static final double SAMPLE_FRACTION = 0.20;

    private final HybridSearchService search;
    private final HybridSearchRepository repo;
    private final QueryEmbedder embedder;
    private final ListingRepository listings;
    private final JdbcClient jdbc;
    private final Judges judges;

    public JudgeCommand(HybridSearchService search, HybridSearchRepository repo, QueryEmbedder embedder,
                        ListingRepository listings, JdbcClient jdbc, Judges judges) {
        this.search = search;
        this.repo = repo;
        this.embedder = embedder;
        this.listings = listings;
        this.jdbc = jdbc;
        this.judges = judges;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (args.getNonOptionArgs().isEmpty() || !args.getNonOptionArgs().getFirst().equals("judge")) return;
        List<Query> queries = EvalFiles.readList("queries.json", Query.class);

        // 1. Pool.
        Map<String, Set<Long>> pool = new LinkedHashMap<>();
        for (Query q : queries) {
            Set<Long> ids = new LinkedHashSet<>();
            for (SearchMode m : SearchMode.values()) ids.addAll(search.rankListings(q.query(), m, POOL_DEPTH));
            pool.put(q.id(), ids);
        }
        int pairs = pool.values().stream().mapToInt(Set::size).sum();
        log.info("judge: {} queries, {} pooled (query, listing) pairs", queries.size(), pairs);

        Map<String, Judgment> done = new ConcurrentHashMap<>();
        if (EvalFiles.exists("qrels.json")) {
            for (Judgment j : EvalFiles.read("qrels.json", Qrels.class).judgments()) done.put(key(j.queryId(), j.listingId()), j);
        }

        // 2. Grade with the primary judge.
        ChatClient primary = judges.client(judges.relevanceModel());
        Map<String, String> queryText = new LinkedHashMap<>();
        queries.forEach(q -> queryText.put(q.id(), q.query()));
        List<String[]> todo = new ArrayList<>();
        pool.forEach((qid, ids) -> ids.forEach(id -> {
            if (!done.containsKey(key(qid, id))) todo.add(new String[]{qid, Long.toString(id)});
        }));
        log.info("judge: {} already graded, {} to grade with {}", done.size(), todo.size(), judges.relevanceModel());
        gradeAll(todo, queryText, primary, done);

        List<Judgment> judgments = new ArrayList<>();
        pool.forEach((qid, ids) -> ids.forEach(id -> {
            Judgment j = done.get(key(qid, id));
            if (j != null) judgments.add(j);
        }));

        // 3. Second judge on a seeded 20% sample.
        List<Judgment> sample = new ArrayList<>(judgments);
        Collections.shuffle(sample, new Random(42));
        sample = sample.subList(0, (int) Math.ceil(sample.size() * SAMPLE_FRACTION));
        ChatClient second = judges.client(judges.secondModel());
        Map<String, Judgment> secondGrades = new ConcurrentHashMap<>();
        gradeAll(sample.stream().map(j -> new String[]{j.queryId(), Long.toString(j.listingId())}).toList(),
                queryText, second, secondGrades);
        int[] r1 = new int[sample.size()], r2 = new int[sample.size()];
        int exact = 0, binary = 0, n = 0;
        StringBuilder sheet = new StringBuilder("""
                # Relevance judgments: hand-check sheet

                A seeded 20%% sample of `qrels.json`, graded by the primary judge (%s) and independently by a
                second judge (%s). Fill the **Human** column with 0/1/2 after reading the listing's reviews,
                then the agreement rate between you and the judges can be computed.

                | # | Query | Listing | Primary | Second | Human | Primary's reason |
                |---|---|---|---|---|---|---|
                """.formatted(judges.relevanceModel(), judges.secondModel()));
        for (Judgment j : sample) {
            Judgment s = secondGrades.get(key(j.queryId(), j.listingId()));
            if (s == null) continue;
            r1[n] = j.grade();
            r2[n] = s.grade();
            if (j.grade() == s.grade()) exact++;
            if ((j.grade() > 0) == (s.grade() > 0)) binary++;
            n++;
            sheet.append("| %d | %s | %d | %d | %d |   | %s |%n".formatted(n, queryText.get(j.queryId()).replace("|", "/"),
                    j.listingId(), j.grade(), s.grade(), j.reason().replace("|", "/")));
        }
        double kappa = Metrics.cohensKappa(java.util.Arrays.copyOf(r1, n), java.util.Arrays.copyOf(r2, n), 2);
        Files.writeString(EvalFiles.dir().resolve("qrels_handcheck.md"), sheet.toString());

        // Keep judgments added by `tune` (listings outside this pool) instead of dropping them.
        Set<String> pooled = new java.util.HashSet<>();
        judgments.forEach(j -> pooled.add(key(j.queryId(), j.listingId())));
        boolean extra = done.values().stream().anyMatch(j -> !pooled.contains(key(j.queryId(), j.listingId())));
        done.values().stream()
                .filter(j -> !pooled.contains(key(j.queryId(), j.listingId())))
                .sorted(java.util.Comparator.comparing(Judgment::queryId).thenComparingLong(Judgment::listingId))
                .forEach(judgments::add);

        var meta = new Qrels.Meta(judges.relevanceModel(), Judges.RELEVANCE_RUBRIC, queries.size(), judgments.size(),
                "top-" + POOL_DEPTH + " union of fts, vector, hybrid; unjudged = 0"
                        + (extra ? "; plus the top-10 of every `tune` configuration on its query split" : ""),
                new Qrels.SecondJudge(judges.secondModel(), n, SAMPLE_FRACTION,
                        n == 0 ? 0 : (double) exact / n, n == 0 ? 0 : (double) binary / n, kappa,
                        "Independent LLM re-grade of a seeded sample. Not a human check: see qrels_handcheck.md."));
        EvalFiles.write("qrels.json", new Qrels(meta, judgments));
        long g0 = judgments.stream().filter(j -> j.grade() == 0).count();
        long g1 = judgments.stream().filter(j -> j.grade() == 1).count();
        long g2 = judgments.stream().filter(j -> j.grade() == 2).count();
        log.info("judge: wrote {} judgments (0:{} 1:{} 2:{}); second-judge sample {} exact {}% binary {}% kappa {}",
                judgments.size(), g0, g1, g2, n, pct(exact, n), pct(binary, n), "%.3f".formatted(kappa));
    }

    private void gradeAll(List<String[]> todo, Map<String, String> queryText, ChatClient chat, Map<String, Judgment> out)
            throws Exception {
        Semaphore permits = new Semaphore(8);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (String[] t : todo) {
                fs.add(pool.submit(() -> {
                    permits.acquireUninterruptibly();
                    try {
                        String qid = t[0];
                        long id = Long.parseLong(t[1]);
                        Judgment j = grade(chat, qid, queryText.get(qid), id);
                        if (j != null) out.put(key(qid, id), j);
                    } finally {
                        permits.release();
                    }
                }));
            }
            int i = 0;
            for (Future<?> f : fs) {
                f.get();
                if (++i % 100 == 0) log.info("judge: {}/{}", i, todo.size());
            }
        }
    }

    Judgment grade(ChatClient chat, String qid, String query, long listingId) {
        ListingRow l = listings.findById(listingId).orElseThrow();
        List<RankedReview> top = repo.rank(query, embedder.embedLiteral(query), SearchMode.HYBRID,
                new Scope.Listing(listingId), 100, 10);
        Set<Long> ids = new LinkedHashSet<>();
        top.forEach(r -> ids.add(r.reviewId()));
        ids.addAll(jdbc.sql("SELECT id FROM reviews WHERE listing_id = :id ORDER BY review_date DESC LIMIT 5")
                .param("id", listingId).query(Long.class).list());
        List<String> texts = jdbc.sql("SELECT comments_redacted FROM reviews WHERE id IN (:ids)")
                .param("ids", List.copyOf(ids)).query(String.class).list();

        StringBuilder u = new StringBuilder();
        u.append("Query: ").append(query).append("\n\nListing: ").append(l.name())
                .append("\nRoom type: ").append(l.roomType()).append(", guests: ").append(l.accommodates())
                .append(", neighbourhood: ").append(l.neighbourhood()).append('\n');
        if (l.description() != null) u.append("Description: ").append(cut(l.description(), 800)).append('\n');
        if (!l.amenities().isEmpty()) u.append("Amenities: ").append(String.join(", ", l.amenities().subList(0, Math.min(40, l.amenities().size())))).append('\n');
        u.append("\nGuest review excerpts:\n");
        for (String t : texts) u.append("- ").append(cut(t, 400)).append('\n');

        JsonNode n = Judges.callJson(chat, Judges.RELEVANCE_RUBRIC, u.toString()).orElse(null);
        if (n == null || !n.path("grade").canConvertToInt()) {
            log.warn("judge: no valid grade for {} / {}", qid, listingId);
            return null;
        }
        int g = Math.max(0, Math.min(2, n.path("grade").asInt()));
        return new Judgment(qid, listingId, g, n.path("reason").asText(""));
    }

    static String key(String qid, long id) {
        return qid + "#" + id;
    }

    static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    static String pct(int a, int n) {
        return n == 0 ? "-" : "%.1f".formatted(100.0 * a / n);
    }
}
