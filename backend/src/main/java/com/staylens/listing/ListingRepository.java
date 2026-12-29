package com.staylens.listing;

import com.staylens.listing.ListingApi.Review;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class ListingRepository {

    private final JdbcClient jdbc;

    public ListingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ListingRow(long id, String name, String description, String neighbourhood, String roomType,
                             Integer priceCents, Integer accommodates, Double bedrooms, Double rating,
                             Integer reviewCount, Double latitude, Double longitude, String pictureUrl,
                             List<String> amenities) {}

    private static final String COLUMNS = """
            id, name, description, neighbourhood, room_type, price_cents, accommodates, bedrooms,
            rating, review_count, latitude, longitude, picture_url, amenities""";

    public Optional<ListingRow> findById(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM listings WHERE id = :id")
                .param("id", id)
                .query(ListingRepository::map)
                .optional();
    }

    public Map<Long, ListingRow> findByIds(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<Long, ListingRow> out = new HashMap<>();
        jdbc.sql("SELECT " + COLUMNS + " FROM listings WHERE id IN (:ids)")
                .param("ids", ids)
                .query(ListingRepository::map)
                .list()
                .forEach(r -> out.put(r.id(), r));
        return out;
    }

    public List<Review> reviews(long listingId) {
        return jdbc.sql("""
                        SELECT id, review_date, comments_redacted FROM reviews
                        WHERE listing_id = :id ORDER BY review_date DESC NULLS LAST, id DESC""")
                .param("id", listingId)
                .query((rs, i) -> new Review(rs.getLong("id"),
                        rs.getObject("review_date", LocalDate.class), rs.getString("comments_redacted")))
                .list();
    }

    public List<String> neighbourhoods() {
        return jdbc.sql("""
                SELECT neighbourhood FROM listings WHERE neighbourhood IS NOT NULL
                GROUP BY neighbourhood ORDER BY count(*) DESC, neighbourhood""").query(String.class).list();
    }

    public List<String> roomTypes() {
        return jdbc.sql("""
                SELECT room_type FROM listings WHERE room_type IS NOT NULL
                GROUP BY room_type ORDER BY count(*) DESC, room_type""").query(String.class).list();
    }

    public int maxPriceCents() {
        return jdbc.sql("SELECT coalesce(max(price_cents), 0) FROM listings").query(Integer.class).single();
    }

    private static ListingRow map(ResultSet rs, int i) throws SQLException {
        return new ListingRow(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("neighbourhood"),
                rs.getString("room_type"),
                rs.getObject("price_cents", Integer.class),
                rs.getObject("accommodates", Integer.class),
                toDouble(rs.getBigDecimal("bedrooms")),
                toDouble(rs.getBigDecimal("rating")),
                rs.getObject("review_count", Integer.class),
                rs.getObject("latitude", Double.class),
                rs.getObject("longitude", Double.class),
                rs.getString("picture_url"),
                toList(rs.getArray("amenities")));
    }

    private static Double toDouble(BigDecimal d) {
        return d == null ? null : d.doubleValue();
    }

    private static List<String> toList(Array a) throws SQLException {
        if (a == null) return List.of();
        return Arrays.asList((String[]) a.getArray());
    }
}
