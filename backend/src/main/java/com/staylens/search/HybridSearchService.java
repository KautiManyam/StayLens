package com.staylens.search;

import com.staylens.listing.ListingRepository;
import com.staylens.listing.ListingRepository.ListingRow;
import com.staylens.search.HybridSearchRepository.Fusion;
import com.staylens.search.HybridSearchRepository.RankedReview;
import com.staylens.search.HybridSearchRepository.Scope;
import com.staylens.search.HybridSearchRepository.Snippet;
import com.staylens.search.SearchApi.Evidence;
import com.staylens.search.SearchApi.ListingHit;
import com.staylens.search.SearchApi.SearchRequest;
import com.staylens.search.SearchApi.SearchResponse;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hybrid search: fuse review-level FTS and vector ranks with RRF (in SQL), then roll reviews up
 * to listings. Per-mode knobs (candidate depth, RRF k, roll-up) come from {@link #tuning}; a
 * listing's evidence is always its 3 best reviews.
 */
@Service
public class HybridSearchService {

    static final int EVIDENCE_PER_LISTING = 3;

    private final HybridSearchRepository repo;
    private final ListingRepository listings;
    private final QueryEmbedder embedder;
    private final Timer timer;

    public HybridSearchService(HybridSearchRepository repo, ListingRepository listings,
                               QueryEmbedder embedder, MeterRegistry meters) {
        this.repo = repo;
        this.listings = listings;
        this.embedder = embedder;
        this.timer = Timer.builder("staylens.search.latency")
                .description("End-to-end /api/search latency, embedding included")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(meters);
    }

    public SearchResponse search(SearchRequest req) {
        long start = System.nanoTime();
        SearchResponse resp = timer.record(() -> doSearch(req, start));
        return resp;
    }

    private SearchResponse doSearch(SearchRequest req, long start) {
        String query = req.query().strip();
        SearchMode mode = req.modeOrDefault();
        SearchTuning t = tuning(mode);
        String qvec = mode == SearchMode.FTS ? null : embedder.embedLiteral(query);

        List<Scored> top = rank(query, qvec, mode, req.filtersOrEmpty(), req.limitOrDefault(), t);

        List<Long> listingIds = top.stream().map(Scored::listingId).toList();
        List<Long> reviewIds = top.stream().flatMap(s -> s.evidence().stream()).map(RankedReview::reviewId).toList();
        Map<Long, ListingRow> rows = listings.findByIds(listingIds);
        Map<Long, Snippet> snippets = repo.snippets(query, reviewIds);

        List<ListingHit> hits = new ArrayList<>(top.size());
        for (Scored s : top) {
            ListingRow l = rows.get(s.listingId());
            if (l == null) continue;
            List<Evidence> evidence = s.evidence().stream()
                    .map(r -> snippets.get(r.reviewId()))
                    .filter(java.util.Objects::nonNull)
                    .map(sn -> new Evidence(sn.reviewId(), sn.snippetHtml(), sn.date()))
                    .toList();
            hits.add(new ListingHit(l.id(), l.name(), l.neighbourhood(), l.roomType(), l.priceCents(),
                    l.rating(), l.reviewCount(), l.pictureUrl(), round(s.score()), evidence));
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        return new SearchResponse(query, mode, hits, ms);
    }

    private static double round(double v) {
        return Math.round(v * 1e6) / 1e6;
    }

    /**
     * The tuning each mode runs with: each mode's best configuration on the 30 dev queries, chosen by
     * {@code tune} (see data/eval/tuning.md; reported there on the 30 held-out test queries).
     */
    public static SearchTuning tuning(SearchMode mode) {
        return switch (mode) {
            case HYBRID -> new SearchTuning(300, Fusion.STANDARD, 3, 1.0);
            case FTS -> new SearchTuning(300, new Fusion(10, 1.0, 1.0), 5, 1.0);
            case VECTOR -> new SearchTuning(300, new Fusion(10, 1.0, 1.0), 10, 1.0);
        };
    }

    record Scored(long listingId, double score, List<RankedReview> evidence) {}

    /** Fuse, then roll reviews up to listings (reviews arrive best-first). */
    private List<Scored> rank(String query, String qvec, SearchMode mode, SearchApi.Filters filters, int limit,
                              SearchTuning t) {
        List<RankedReview> ranked = repo.rank(query, qvec, mode, new Scope.Global(filters),
                t.depth(), t.fusedLimit(), t.fusion());
        int keep = Math.max(t.rollupN(), EVIDENCE_PER_LISTING);
        Map<Long, List<RankedReview>> byListing = new LinkedHashMap<>();
        for (RankedReview r : ranked) {
            List<RankedReview> best = byListing.computeIfAbsent(r.listingId(), k -> new ArrayList<>(keep));
            if (best.size() < keep) best.add(r);
        }
        return byListing.entrySet().stream()
                .map(e -> new Scored(e.getKey(),
                        t.rollup(e.getValue().stream().mapToDouble(RankedReview::rrf).toArray()),
                        e.getValue().subList(0, Math.min(EVIDENCE_PER_LISTING, e.getValue().size()))))
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparingLong(Scored::listingId))
                .limit(limit)
                .toList();
    }

    /** Ranked listing ids under an explicit tuning, for the `tune` command (no snippets, no timer). */
    public List<Long> rankListings(String query, SearchMode mode, int limit, SearchTuning t) {
        String qvec = mode == SearchMode.FTS ? null : embedder.embedLiteral(query);
        return rank(query, qvec, mode, null, limit, t).stream().map(Scored::listingId).toList();
    }

    /** Ranked listing ids only, for the evaluation harness (no snippets). */
    public List<Long> rankListings(String query, SearchMode mode, int limit) {
        return search(new SearchRequest(query, null, limit, mode)).results().stream()
                .map(ListingHit::listingId).toList();
    }
}
