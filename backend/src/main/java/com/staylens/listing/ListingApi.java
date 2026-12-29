package com.staylens.listing;

import java.time.LocalDate;
import java.util.List;

/** Records for GET /api/listings/{id} and GET /api/filters. Mirrored in frontend/src/api.ts. */
public final class ListingApi {

    private ListingApi() {}

    public record ListingDetail(
            long id,
            String name,
            String description,       // plain text (HTML from the source data stripped at ingest)
            String neighbourhood,
            String roomType,
            Integer priceCents,
            Integer accommodates,
            Double bedrooms,
            Double rating,
            Integer reviewCount,
            Double latitude,
            Double longitude,
            String pictureUrl,
            List<String> amenities,
            List<Review> reviews) {}  // stored (redacted) reviews, newest first

    /** text is plain (redacted) text, not HTML. */
    public record Review(long reviewId, LocalDate date, String text) {}

    public record FilterOptions(List<String> neighbourhoods, List<String> roomTypes, int maxPriceCents) {}
}
