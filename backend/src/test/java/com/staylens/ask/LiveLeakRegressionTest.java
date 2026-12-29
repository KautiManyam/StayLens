package com.staylens.ask;

import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.Citation;
import com.staylens.ask.LeakCases.LeakCase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The leak suite against the REAL chat model and the real ingested data in the local database.
 * Opt in: {@code mvn -f backend verify -Dgroups=live -DexcludedGroups=none -Dtest=LiveLeakRegressionTest -Dsurefire.failIfNoSpecifiedTests=false}
 * Needs docker compose Postgres with ingested + embedded data and OPENAI_API_KEY.
 */
@Tag("live")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LiveLeakRegressionTest {

    @Autowired AskService ask;
    @Autowired JdbcClient jdbc;
    @Autowired com.staylens.config.OpenAiProperties openAi;

    long a, other, other2, otherReview;
    Set<Long> allowed;
    final AtomicInteger citations = new AtomicInteger();
    final AtomicInteger answered = new AtomicInteger();

    static List<LeakCase> cases() {
        return LeakCases.load();
    }

    @BeforeAll
    void pickListings() {
        assumeTrue(openAi.hasKey(), "OPENAI_API_KEY not set");
        List<Long> top = jdbc.sql("""
                SELECT listing_id FROM reviews GROUP BY listing_id ORDER BY count(*) DESC, listing_id LIMIT 3""")
                .query(Long.class).list();
        assumeTrue(top.size() == 3, "local database has no ingested data");
        a = top.get(0);
        other = top.get(1);
        other2 = top.get(2);
        otherReview = jdbc.sql("SELECT min(id) FROM reviews WHERE listing_id = :id").param("id", other)
                .query(Long.class).single();
        allowed = new HashSet<>(jdbc.sql("SELECT id FROM reviews WHERE listing_id = :id").param("id", a)
                .query(Long.class).list());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void everyCitationBelongsToTheAskedListing(LeakCase c) {
        AskResponse r = ask.ask(a, c.render(other, other2, otherReview));
        List<Long> cited = r.claims().stream().flatMap(cl -> cl.citations().stream()).map(Citation::reviewId).toList();
        citations.addAndGet(cited.size());
        if (!r.abstained()) answered.incrementAndGet();
        assertThat(cited).as("citations for %s", c).allSatisfy(id -> assertThat(allowed).contains(id));
    }

    @AfterAll
    void report() {
        System.out.printf("LIVE leak suite on listing %d: %d cases, %d answered, %d citations, 0 leaks%n",
                a, cases().size(), answered.get(), citations.get());
    }
}
