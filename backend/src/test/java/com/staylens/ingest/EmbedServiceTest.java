package com.staylens.ingest;

import com.staylens.IntegrationTest;
import com.staylens.ai.EmbeddingClient;
import com.staylens.ai.FakeEmbeddingClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Embedding backfill against a real pgvector Postgres with the deterministic fake client. */
@IntegrationTest
class EmbedServiceTest {

    static final long LISTING = 9_300_000_001L;
    static final int REVIEWS = 250; // 3 batches of 100: exercises the semaphore and a partial last batch

    @Autowired EmbedService embed;
    @Autowired EmbeddingClient client;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void seed() {
        jdbc.sql("INSERT INTO listings (id, name) VALUES (?, 'Embed fixture')").param(LISTING).update();
        for (int i = 0; i < REVIEWS; i++) {
            jdbc.sql("INSERT INTO reviews (id, listing_id, comments_redacted) VALUES (?, ?, ?)")
                    .params(9_300_000_000L + i, LISTING, "Review " + i + ": quiet cabin, hot tub, great host [HOST].")
                    .update();
        }
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM reviews WHERE listing_id = ?").param(LISTING).update();
        jdbc.sql("DELETE FROM listings WHERE id = ?").param(LISTING).update();
    }

    @Test
    void backfillIsCompleteAndResumable() {
        assertThat(client).isInstanceOf(FakeEmbeddingClient.class);

        var first = embed.embedMissing(100, 4);
        assertThat(first.failedBatches()).isZero();
        assertThat(first.embedded()).isGreaterThanOrEqualTo(REVIEWS);
        assertThat(first.totalTokens()).isPositive();
        assertThat(nullCount()).isZero();

        // the stored vector is exactly what the client returned for the redacted text
        String text = jdbc.sql("SELECT comments_redacted FROM reviews WHERE id = ?").param(9_300_000_007L)
                .query(String.class).single();
        String literal = EmbedService.toVectorLiteral(((FakeEmbeddingClient) client).vectorFor(text));
        Double distance = jdbc.sql("SELECT embedding <=> CAST(? AS vector) FROM reviews WHERE id = ?")
                .params(literal, 9_300_000_007L).query(Double.class).single();
        assertThat(distance).isLessThan(1e-5);

        // second run has nothing to do
        var second = embed.embedMissing(100, 4);
        assertThat(second.pending()).isZero();
        assertThat(second.embedded()).isZero();
        assertThat(second.totalTokens()).isZero();

        // resumable: only the gaps are filled
        jdbc.sql("UPDATE reviews SET embedding = NULL WHERE listing_id = ? AND id % 50 = 0").param(LISTING).update();
        var third = embed.embedMissing(100, 4);
        assertThat(third.pending()).isEqualTo(5);
        assertThat(third.embedded()).isEqualTo(5);
        assertThat(nullCount()).isZero();

        // the HNSW index from V2 exists and is usable
        assertThat(jdbc.sql("SELECT count(*) FROM pg_indexes WHERE indexname = 'reviews_embedding_hnsw'")
                .query(Long.class).single()).isEqualTo(1);
    }

    private long nullCount() {
        return jdbc.sql("SELECT count(*) FROM reviews WHERE embedding IS NULL").query(Long.class).single();
    }
}
