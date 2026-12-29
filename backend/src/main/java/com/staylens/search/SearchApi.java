package com.staylens.search;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Request/response records for POST /api/search. Mirrored in frontend/src/api.ts. */
public final class SearchApi {

    private SearchApi() {}

    public record SearchRequest(
            @NotBlank @Size(max = 500) String query,
            @Valid Filters filters,
            @Min(1) @Max(50) Integer limit,
            SearchMode mode) {

        public int limitOrDefault() { return limit == null ? 10 : limit; }

        public SearchMode modeOrDefault() { return mode == null ? SearchMode.HYBRID : mode; }

        public Filters filtersOrEmpty() { return filters == null ? Filters.NONE : filters; }
    }

    public record Filters(
            @Min(0) Integer maxPriceCents,
            @Min(1) Integer minGuests,
            String roomType,
            String neighbourhood) {
        public static final Filters NONE = new Filters(null, null, null, null);
    }

    public record SearchResponse(
            String query,
            SearchMode mode,
            List<ListingHit> results,
            long latencyMs) {}

    public record ListingHit(
            long listingId,
            String name,
            String neighbourhood,
            String roomType,
            Integer priceCents,
            Double rating,
            Integer reviewCount,
            String pictureUrl,
            double score,
            List<Evidence> evidence) {}

    /** snippetHtml is HTML-escaped review text whose only tags are &lt;mark&gt;...&lt;/mark&gt;. */
    public record Evidence(long reviewId, String snippetHtml, LocalDate date) {}
}
