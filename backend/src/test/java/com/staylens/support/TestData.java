package com.staylens.support;

import com.staylens.ai.EmbeddingClient;
import com.staylens.search.Vectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Seeds listings and reviews (with embeddings) straight into the test database. */
public final class TestData {

    private final JdbcClient jdbc;
    private final EmbeddingClient embeddings;

    public TestData(JdbcClient jdbc, EmbeddingClient embeddings) {
        this.jdbc = jdbc;
        this.embeddings = embeddings;
    }

    public void clear() {
        jdbc.sql("DELETE FROM ask_log").update();
        jdbc.sql("DELETE FROM reviews").update();
        jdbc.sql("DELETE FROM listings").update();
    }

    public void listing(long id, String name, String roomType, int priceCents, int guests, String hood) {
        jdbc.sql("""
                        INSERT INTO listings (id, name, description, neighbourhood, room_type, price_cents,
                                              accommodates, bedrooms, rating, review_count, amenities)
                        VALUES (:id, :name, 'A test listing', :hood, :room, :price, :guests, 2, 4.8, 0, ARRAY['Wifi'])""")
                .param("id", id).param("name", name).param("hood", hood).param("room", roomType)
                .param("price", priceCents).param("guests", guests)
                .update();
    }

    public void review(long id, long listingId, String text) {
        jdbc.sql("""
                        INSERT INTO reviews (id, listing_id, review_date, comments_redacted, embedding)
                        VALUES (:id, :listing, DATE '2026-01-01' + (:id % 300)::int, :text, CAST(:vec AS vector))""")
                .param("id", id).param("listing", listingId).param("text", text)
                .param("vec", Vectors.literal(embeddings.embed(text)))
                .update();
        jdbc.sql("UPDATE listings SET review_count = review_count + 1 WHERE id = :id").param("id", listingId).update();
    }
}
