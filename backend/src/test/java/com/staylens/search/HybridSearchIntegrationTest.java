package com.staylens.search;

import com.staylens.IntegrationTest;
import com.staylens.ai.EmbeddingClient;
import com.staylens.search.HybridSearchRepository.RankedReview;
import com.staylens.search.HybridSearchRepository.Scope;
import com.staylens.search.SearchApi.Filters;
import com.staylens.search.SearchApi.ListingHit;
import com.staylens.search.SearchApi.SearchRequest;
import com.staylens.search.SearchApi.SearchResponse;
import com.staylens.support.ConceptEmbeddingClient;
import com.staylens.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class HybridSearchIntegrationTest {

    @TestBean EmbeddingClient embeddingClient;

    static EmbeddingClient embeddingClient() {
        return new ConceptEmbeddingClient();
    }

    @Autowired JdbcClient jdbc;
    @Autowired HybridSearchRepository repo;
    @Autowired HybridSearchService service;
    @Autowired QueryEmbedder embedder;
    @Autowired TestRestTemplate rest;

    static final long HOT_TUB_HOUSE = 1, CITY_ROOM = 2, BIG_CABIN = 3;

    @BeforeEach
    void seed() {
        TestData data = new TestData(jdbc, embeddingClient);
        data.clear();
        data.listing(HOT_TUB_HOUSE, "Mountain house with hot tub", "Entire home/apt", 15_000, 4, "28801");
        data.listing(CITY_ROOM, "Downtown private room", "Private room", 8_000, 2, "28803");
        data.listing(BIG_CABIN, "Big family cabin", "Entire home/apt", 30_000, 8, "28801");

        data.review(101, HOT_TUB_HOUSE, "The hot tub on the deck was the highlight of our trip.");
        data.review(102, HOT_TUB_HOUSE, "Great host, spotless kitchen, would book again.");
        data.review(103, HOT_TUB_HOUSE, "Peaceful and calm, perfect for reading.");
        data.review(201, CITY_ROOM, "Lots of traffic sounds at night from the main road.");
        data.review(202, CITY_ROOM, "Easy stroll to restaurants and bars downtown.");
        data.review(203, CITY_ROOM, "Comfortable bed. Watch out for <script>alert(1)</script> nothing.");
        data.review(301, BIG_CABIN, "Plenty of driveway parking for three cars.");
        data.review(302, BIG_CABIN, "Our dogs loved the fenced yard.");
        data.review(303, BIG_CABIN, "Fast internet, we streamed everything with no issues.");
    }

    private List<RankedReview> rank(String q, SearchMode mode, Filters filters) {
        String qvec = mode == SearchMode.FTS ? null : embedder.embedLiteral(q);
        return repo.rank(q, qvec, mode, new Scope.Global(filters), 100, 300);
    }

    @Test
    void ftsFindsExactPhrase() {
        List<RankedReview> r = rank("hot tub", SearchMode.FTS, Filters.NONE);
        assertThat(r).isNotEmpty();
        assertThat(r.getFirst().reviewId()).isEqualTo(101);
        assertThat(r).allSatisfy(x -> {
            assertThat(x.ftsRank()).isNotNull();
            assertThat(x.vecRank()).isNull();
        });
    }

    @Test
    void weightedFusionAppliesPerRankingWeightsAndK() {
        String q = "quiet place with fast wifi";
        var fusion = new HybridSearchRepository.Fusion(10, 1.0, 2.0);
        List<RankedReview> hybrid = repo.rank(q, embedder.embedLiteral(q), SearchMode.HYBRID,
                new Scope.Global(Filters.NONE), 100, 300, fusion);
        assertThat(hybrid).isNotEmpty();
        for (RankedReview r : hybrid) {
            double expected = (r.ftsRank() == null ? 0 : 1.0 / (10 + r.ftsRank()))
                    + (r.vecRank() == null ? 0 : 2.0 / (10 + r.vecRank()));
            assertThat(r.rrf()).isCloseTo(expected, org.assertj.core.data.Offset.offset(1e-9));
        }
        assertThat(hybrid).extracting(RankedReview::rrf).isSortedAccordingTo((a, b) -> Double.compare(b, a));
    }

    @Test
    void ftsMissesParaphraseButVectorFindsIt() {
        // "noisy street" shares no lexeme with "Lots of traffic sounds at night from the main road."
        assertThat(rank("noisy street", SearchMode.FTS, Filters.NONE))
                .extracting(RankedReview::reviewId).doesNotContain(201L);

        List<RankedReview> vec = rank("noisy street", SearchMode.VECTOR, Filters.NONE);
        assertThat(vec.getFirst().reviewId()).isEqualTo(201);
        assertThat(vec.getFirst().distance()).isLessThan(vec.get(1).distance());
    }

    @Test
    void hybridReturnsUnionOrderedByRrf() {
        String q = "quiet place with fast wifi";
        Set<Long> fts = ids(rank(q, SearchMode.FTS, Filters.NONE));
        Set<Long> vec = ids(rank(q, SearchMode.VECTOR, Filters.NONE));
        List<RankedReview> hybrid = rank(q, SearchMode.HYBRID, Filters.NONE);

        Set<Long> union = new HashSet<>(fts);
        union.addAll(vec);
        assertThat(ids(hybrid)).isEqualTo(union);

        for (RankedReview r : hybrid) {
            double expected = (r.ftsRank() == null ? 0 : 1.0 / (60 + r.ftsRank()))
                    + (r.vecRank() == null ? 0 : 1.0 / (60 + r.vecRank()));
            assertThat(r.rrf()).isCloseTo(expected, org.assertj.core.data.Offset.offset(1e-9));
        }
        assertThat(hybrid).extracting(RankedReview::rrf).isSortedAccordingTo((a, b) -> Double.compare(b, a));
        // A review found by both rankings beats one found by only one at the same rank.
        RankedReview both = hybrid.stream().filter(r -> r.ftsRank() != null && r.vecRank() != null).findFirst().orElseThrow();
        assertThat(hybrid.getFirst().rrf()).isGreaterThanOrEqualTo(both.rrf());
    }

    @Test
    void filtersAreAppliedInsideBothRankings() {
        Filters cheap = new Filters(10_000, null, null, null);
        assertThat(rank("parking dogs hot tub traffic", SearchMode.HYBRID, cheap))
                .isNotEmpty().allSatisfy(r -> assertThat(r.listingId()).isEqualTo(CITY_ROOM));

        Filters bigGroup = new Filters(null, 6, null, null);
        assertThat(rank("parking", SearchMode.HYBRID, bigGroup))
                .isNotEmpty().allSatisfy(r -> assertThat(r.listingId()).isEqualTo(BIG_CABIN));

        Filters entire = new Filters(null, null, "Entire home/apt", "28801");
        assertThat(rank("traffic sounds", SearchMode.HYBRID, entire))
                .isNotEmpty().allSatisfy(r -> assertThat(r.listingId()).isIn(HOT_TUB_HOUSE, BIG_CABIN));
    }

    @Test
    void listingScopeNeverReturnsOtherListings() {
        String q = "hot tub parking dogs traffic";
        List<RankedReview> r = repo.rank(q, embedder.embedLiteral(q), SearchMode.HYBRID,
                new Scope.Listing(BIG_CABIN), 100, 8);
        assertThat(r).hasSize(3).allSatisfy(x -> assertThat(x.listingId()).isEqualTo(BIG_CABIN));
    }

    @Test
    void serviceRollsUpToListingsWithHighlightedEvidence() {
        SearchResponse resp = service.search(new SearchRequest("hot tub", null, 10, SearchMode.HYBRID));
        ListingHit first = resp.results().getFirst();
        assertThat(first.listingId()).isEqualTo(HOT_TUB_HOUSE);
        assertThat(first.evidence()).hasSizeBetween(1, 3);
        assertThat(first.evidence().getFirst().snippetHtml()).contains("<mark>hot</mark>").contains("<mark>tub</mark>");
        // score = sum of its top-3 review RRF scores; results sorted by score
        assertThat(resp.results()).extracting(ListingHit::score).isSortedAccordingTo((a, b) -> Double.compare(b, a));
    }

    @Test
    void snippetsEscapeEverythingButMark() {
        SearchResponse resp = service.search(new SearchRequest("comfortable bed script", null, 10, SearchMode.FTS));
        String html = resp.results().stream().filter(h -> h.listingId() == CITY_ROOM).findFirst().orElseThrow()
                .evidence().getFirst().snippetHtml();
        // ts_headline drops tag-like tokens itself; whatever is left must contain no tags but <mark>.
        assertThat(html).doesNotContain("<script");
        assertThat(html.replace("<mark>", "").replace("</mark>", "")).doesNotContain("<").doesNotContain(">");
    }

    @Test
    void restEndpointValidatesAndReturnsResults() {
        var ok = rest.postForEntity("/api/search",
                Map.of("query", "hot tub", "limit", 5, "mode", "hybrid"), SearchResponse.class);
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getBody().results()).isNotEmpty();
        assertThat(ok.getBody().mode()).isEqualTo(SearchMode.HYBRID);

        // ids are JSON strings: Inside Airbnb ids exceed 2^53 (JS Number.MAX_SAFE_INTEGER)
        String raw = rest.postForEntity("/api/search", Map.of("query", "hot tub"), String.class).getBody();
        assertThat(raw).contains("\"listingId\":\"1\"").contains("\"reviewId\":\"101\"");

        var bad = rest.postForEntity("/api/search", Map.of("query", " "), String.class);
        assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void stopwordOnlyQueryDoesNotError() {
        assertThat(rank("is there a", SearchMode.FTS, Filters.NONE)).isEmpty();
        assertThat(rank("is there a", SearchMode.HYBRID, Filters.NONE)).isNotEmpty(); // vector still answers
    }

    private static Set<Long> ids(List<RankedReview> r) {
        Set<Long> s = new HashSet<>();
        r.forEach(x -> s.add(x.reviewId()));
        return s;
    }
}
