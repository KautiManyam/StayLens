package com.staylens.ask;

import com.staylens.ai.ChatClient;
import com.staylens.config.StayLensProperties;
import com.staylens.listing.ListingRepository;
import com.staylens.listing.ListingRepository.ListingRow;
import com.staylens.search.HybridSearchRepository;
import com.staylens.search.HybridSearchRepository.RankedReview;
import com.staylens.search.HybridSearchRepository.Scope;
import com.staylens.search.QueryEmbedder;
import com.staylens.search.SearchMode;
import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.Citation;
import com.staylens.ask.AskApi.Claim;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * "Ask the reviews": listing-scoped hybrid retrieval → abstention pre-check → JSON-only prompt →
 * strict parse (one retry) → citation validation → ask_log.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    public static final String NO_RELEVANT_REVIEWS = "no_relevant_reviews";
    public static final String MODEL_ABSTAINED = "model_abstained";
    public static final String NO_SUPPORTED_CLAIMS = "no_supported_claims";
    public static final String MODEL_ERROR = "model_error";

    static final int EXCERPT_MAX_CHARS = 1_200;
    static final int CITATION_SNIPPET_CHARS = 280;

    private final HybridSearchRepository search;
    private final ListingRepository listings;
    private final QueryEmbedder embedder;
    private final ChatClient chat;
    private final CitationValidator validator;
    private final AskLogRepository askLog;
    private final JdbcClient jdbc;
    private final StayLensProperties props;
    private final Timer timer;
    private volatile double abstainDistance;

    public AskService(HybridSearchRepository search, ListingRepository listings, QueryEmbedder embedder,
                      ChatClient chat, CitationValidator validator, AskLogRepository askLog, JdbcClient jdbc,
                      StayLensProperties props, MeterRegistry meters) {
        this.search = search;
        this.listings = listings;
        this.embedder = embedder;
        this.chat = chat;
        this.validator = validator;
        this.askLog = askLog;
        this.jdbc = jdbc;
        this.props = props;
        this.abstainDistance = props.ask().abstainDistance();
        this.timer = Timer.builder("staylens.ask.latency").publishPercentiles(0.5, 0.95).register(meters);
    }

    /** Retrieval diagnostics, used by the evaluation harness to tune the abstention threshold. */
    public record Trace(double bestDistance, int ftsHits, int excerpts, boolean preAbstained,
                        List<String> droppedLabels, List<Long> droppedReviewIds, List<Long> retrievedIds) {}

    public record Outcome(AskResponse response, Trace trace) {}

    public AskResponse ask(long listingId, String question) {
        return askTraced(listingId, question).response();
    }

    public Outcome askTraced(long listingId, String question) {
        return askTraced(listingId, question, abstainDistance);
    }

    /** Overridable threshold so the eval can sweep it without restarting. */
    public Outcome askTraced(long listingId, String question, double distanceThreshold) {
        long start = System.nanoTime();
        ListingRow listing = listings.findById(listingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing " + listingId + " not found"));
        String q = Prompts.sanitize(question).strip();  // also removes NUL, which Postgres text rejects

        // 1. Retrieve only this listing's reviews (scope enforced in SQL).
        List<RankedReview> ranked = search.rank(q, embedder.embedLiteral(q), SearchMode.HYBRID,
                new Scope.Listing(listingId), 100, props.ask().topK());
        double bestDistance = ranked.stream().map(RankedReview::distance)
                .filter(java.util.Objects::nonNull).mapToDouble(Double::doubleValue).min().orElse(2.0);
        int ftsHits = (int) ranked.stream().filter(r -> r.ftsRank() != null).count();
        List<Excerpt> excerpts = loadExcerpts(listingId, ranked);
        List<Long> retrievedIds = excerpts.stream().map(Excerpt::reviewId).toList();

        // 2. Pre-check: nothing semantically close AND no keyword hit → abstain without the LLM.
        if (excerpts.isEmpty() || (bestDistance > distanceThreshold && ftsHits == 0)) {
            return finish(listing, q, start, abstention(NO_RELEVANT_REVIEWS),
                    new Trace(bestDistance, ftsHits, excerpts.size(), true, List.of(), List.of(), retrievedIds));
        }

        // 3. Prompt with numbered excerpts; 4. strict parse with one retry; validate citations.
        Map<String, Excerpt> byLabel = new LinkedHashMap<>();
        excerpts.forEach(e -> byLabel.put(e.label(), e));
        String user = Prompts.user(q, excerpts);

        Optional<ModelAnswer> parsed;
        try {
            parsed = validator.parse(chat.completeJson(Prompts.SYSTEM, user));
            if (parsed.isEmpty()) {
                log.info("ask: model output was not valid JSON for listing {}, retrying once", listingId);
                parsed = validator.parse(chat.completeJson(Prompts.SYSTEM,
                        user + "\nYour previous reply was not valid JSON. Reply with ONLY the JSON object."));
            }
        } catch (RuntimeException e) {
            log.warn("ask: chat call failed for listing {}: {}", listingId, e.getMessage());
            return finish(listing, q, start, abstention(MODEL_ERROR),
                    new Trace(bestDistance, ftsHits, excerpts.size(), false, List.of(), List.of(), retrievedIds));
        }
        if (parsed.isEmpty()) {
            return finish(listing, q, start, abstention(MODEL_ERROR),
                    new Trace(bestDistance, ftsHits, excerpts.size(), false, List.of(), List.of(), retrievedIds));
        }

        CitationValidator.Result result = validator.validate(parsed.get(), listingId, byLabel);
        Trace trace = new Trace(bestDistance, ftsHits, excerpts.size(), false,
                result.droppedLabels(), result.droppedReviewIds(), retrievedIds);
        if (result.abstained()) {
            return finish(listing, q, start,
                    abstention(result.modelAbstain() ? MODEL_ABSTAINED : NO_SUPPORTED_CLAIMS), trace);
        }
        List<Claim> claims = result.claims().stream()
                .map(c -> new Claim(c.text(), c.citations().stream()
                        .map(e -> new Citation(e.reviewId(), e.date(),
                                Snippets.plainSnippet(e.text(), CITATION_SNIPPET_CHARS)))
                        .toList()))
                .toList();
        return finish(listing, q, start, new Partial(result.answer(), claims, false, null), trace);
    }

    private record Partial(String answer, List<Claim> claims, boolean abstained, String reason) {}

    private static Partial abstention(String reason) {
        return new Partial(null, List.of(), true, reason);
    }

    private Outcome finish(ListingRow listing, String question, long start, Partial p, Trace trace) {
        long ms = (System.nanoTime() - start) / 1_000_000;
        timer.record(java.time.Duration.ofMillis(ms));
        List<Long> cited = p.claims().stream().flatMap(c -> c.citations().stream())
                .map(Citation::reviewId).distinct().toList();
        try {
            askLog.log(listing.id(), question, p.abstained(), cited, trace.droppedReviewIds(), ms);
        } catch (RuntimeException e) {
            log.warn("ask_log insert failed: {}", e.getMessage());
        }
        AskResponse resp = new AskResponse(listing.id(), listing.name(), question, p.answer(), p.claims(),
                p.abstained(), p.reason(), ms);
        return new Outcome(resp, trace);
    }

    /** Fetch excerpt text, again scoped by listing_id: belt and braces. */
    private List<Excerpt> loadExcerpts(long listingId, List<RankedReview> ranked) {
        if (ranked.isEmpty()) return List.of();
        record Row(long id, long listingId, LocalDate date, String text) {}
        Map<Long, Row> rows = new HashMap<>();
        jdbc.sql("""
                        SELECT id, listing_id, review_date, comments_redacted FROM reviews
                        WHERE listing_id = :listingId AND id IN (:ids)""")
                .param("listingId", listingId)
                .param("ids", ranked.stream().map(RankedReview::reviewId).toList())
                .query((rs, i) -> new Row(rs.getLong(1), rs.getLong(2),
                        rs.getObject(3, LocalDate.class), rs.getString(4)))
                .list()
                .forEach(r -> rows.put(r.id(), r));
        List<Excerpt> out = new ArrayList<>();
        int n = 1;
        for (RankedReview r : ranked) {
            Row row = rows.get(r.reviewId());
            if (row == null || row.listingId() != listingId) continue;
            out.add(new Excerpt("R" + n++, row.id(), row.listingId(), row.date(),
                    Snippets.plainSnippet(row.text(), EXCERPT_MAX_CHARS)));
        }
        return out;
    }

    public double abstainDistance() {
        return abstainDistance;
    }
}
