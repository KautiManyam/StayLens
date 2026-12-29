package com.staylens.ingest;

import com.staylens.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Ingests the small fixture CSVs (multiline quoted fields, HTML, PII) into a real pgvector Postgres. */
@IntegrationTest
class IngestServiceTest {

    static final Path LISTINGS = Path.of("src/test/resources/fixtures/listings.csv");
    static final Path REVIEWS = Path.of("src/test/resources/fixtures/reviews.csv.gz");
    static final long FIRST_ID = 9_100_000_001L, LAST_ID = 9_100_000_004L;

    /** The same checks we run against the real database after a full ingest. */
    static final String EMAIL_SQL = "SELECT count(*) FROM reviews WHERE comments_redacted ~ '@[A-Za-z0-9-]+\\.[A-Za-z]{2,}'";
    static final String PHONE_SQL = "SELECT count(*) FROM reviews WHERE comments_redacted ~ '\\(?[0-9]{3}\\)?[-. ]?[0-9]{3}[-. ]?[0-9]{4}'";

    @Autowired IngestService ingest;
    @Autowired JdbcClient jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM reviews WHERE listing_id BETWEEN ? AND ?").params(FIRST_ID, LAST_ID).update();
        jdbc.sql("DELETE FROM listings WHERE id BETWEEN ? AND ?").params(FIRST_ID, LAST_ID).update();
    }

    @Test
    void ingestsSelectsAndRedacts() throws Exception {
        var report = ingest.ingest(LISTINGS, REVIEWS, new IngestService.Options(300, 2, 3));

        // listings: 4 read, #4 has too few reviews, #2 has a Spanish description
        assertThat(report.listingsRead()).isEqualTo(4);
        assertThat(report.listingsSelected()).isEqualTo(2);
        assertThat(report.listingsInserted()).isEqualTo(2);
        assertThat(ids("SELECT id FROM listings WHERE id BETWEEN ? AND ? ORDER BY id"))
                .containsExactly(9_100_000_001L, 9_100_000_003L);

        // reviews: auto-generated, Spanish and empty skipped; listing 1 capped at its 3 most recent
        assertThat(report.skippedAuto()).isEqualTo(1);
        assertThat(report.skippedNonEnglish()).isEqualTo(1);
        assertThat(report.skippedEmpty()).isEqualTo(1);
        assertThat(report.reviewsInserted()).isEqualTo(4);
        assertThat(ids("SELECT id FROM reviews WHERE listing_id BETWEEN ? AND ? ORDER BY id"))
                .containsExactly(9_200_000_001L, 9_200_000_002L, 9_200_000_006L, 9_200_000_008L);

        // listing fields parsed from "$1,234.50", the JSON amenities array and HTML description
        Map<String, Object> l = jdbc.sql("SELECT name, description, price_cents, amenities::text AS amenities, "
                        + "neighbourhood, bedrooms, rating FROM listings WHERE id = ?")
                .param(9_100_000_001L).query().singleRow();
        assertThat(l.get("name")).isEqualTo("Cozy & Quiet Cabin");
        assertThat((String) l.get("description")).startsWith("The space\nA quiet cabin").doesNotContain("<");
        assertThat(l.get("price_cents")).isEqualTo(123450);
        assertThat(l.get("amenities")).isEqualTo("{Wifi,\"Hot tub\",Kitchen}");
        assertThat(l.get("neighbourhood")).isEqualTo("28804");
        Map<String, Object> empty = jdbc.sql("SELECT price_cents, bedrooms, rating, cardinality(amenities) AS n "
                + "FROM listings WHERE id = ?").param(9_100_000_003L).query().singleRow();
        assertThat(empty.get("price_cents")).isNull();
        assertThat(empty.get("bedrooms")).isNull();
        assertThat(empty.get("n")).isEqualTo(0);

        // PII is gone: no email, no 10-digit phone, no raw names
        assertThat(count(EMAIL_SQL)).isZero();
        assertThat(count(PHONE_SQL)).isZero();
        for (String name : List.of("Margaret", "Rebecca", "Kimberly", "Christopher", "Elizabeth", "Bryan",
                "Tyler", "Laurel Oak", "ashevillefun", "555", "7911", "Blue Ridge Getaways")) {
            assertThat(count("SELECT count(*) FROM reviews WHERE listing_id BETWEEN " + FIRST_ID + " AND " + LAST_ID
                    + " AND comments_redacted ILIKE '%" + name + "%'")).as(name).isZero();
        }
        assertThat(text(9_200_000_001L)).isEqualTo(
                "[HOST] was a wonderful host!\nShe gave me her cell [PHONE] and her email [EMAIL] in case we got lost.\n\n[GUEST] & family");
        assertThat(text(9_200_000_002L))
                .contains("We met [NAME] and [NAME] from next door", "check [URL] for events", "The house at [ADDRESS] is easy")
                .contains("Grace period for checkout was generous, and May was lovely here.");
        assertThat(text(9_200_000_006L)).isEqualTo("Call [PHONE] or [PHONE] for the key. [GUEST] says hi to [HOST] and [NAME].");
        assertThat(text(9_200_000_008L))
                .isEqualTo("[HOST] was very responsive, and the studio was close to the Blue Ridge Parkway. Thanks [GUEST]");
        assertThat(count("SELECT redaction_count FROM reviews WHERE id = 9200000001")).isEqualTo(4);
        assertThat(count("SELECT redaction_count FROM reviews WHERE id = 9200000006")).isEqualTo(5);
        assertThat(report.redactionsTotal()).isEqualTo(
                count("SELECT sum(redaction_count) FROM reviews WHERE listing_id BETWEEN 9100000001 AND 9100000004"));

        // the generated tsvector is there for full-text search
        assertThat(count("SELECT count(*) FROM reviews WHERE id = 9200000002 AND tsv @@ to_tsquery('english', 'quiet')"))
                .isEqualTo(1);

        // idempotent: a rerun inserts nothing
        var again = ingest.ingest(LISTINGS, REVIEWS, new IngestService.Options(300, 2, 3));
        assertThat(again.listingsInserted()).isZero();
        assertThat(again.reviewsInserted()).isZero();
    }

    private List<Long> ids(String sql) {
        return jdbc.sql(sql).params(FIRST_ID, LAST_ID).query(Long.class).list();
    }

    private long count(String sql) {
        Number n = jdbc.sql(sql).query(Number.class).single();
        return n == null ? 0 : n.longValue();
    }

    private String text(long id) {
        return jdbc.sql("SELECT comments_redacted FROM reviews WHERE id = ?").param(id).query(String.class).single();
    }
}
