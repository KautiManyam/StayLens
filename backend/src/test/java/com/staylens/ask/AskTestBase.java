package com.staylens.ask;

import com.staylens.IntegrationTest;
import com.staylens.ai.ChatClient;
import com.staylens.ai.EmbeddingClient;
import com.staylens.support.ConceptEmbeddingClient;
import com.staylens.support.ScriptedChatClient;
import com.staylens.support.TestData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;

/**
 * Shared context for the ask tests (identical overrides → one cached context, one container).
 * Three listings with reviews about distinct topics.
 */
@IntegrationTest
abstract class AskTestBase {

    static final ScriptedChatClient CHAT = new ScriptedChatClient();

    @TestBean EmbeddingClient embeddingClient;
    @TestBean ChatClient chatClient;

    static EmbeddingClient embeddingClient() {
        return new ConceptEmbeddingClient();
    }

    static ChatClient chatClient() {
        return CHAT;
    }

    @Autowired JdbcClient jdbc;
    @Autowired AskService askService;

    static final long A = 1001, B = 1002, C = 1003;

    void seed() {
        CHAT.reset();
        TestData d = new TestData(jdbc, embeddingClient);
        d.clear();
        d.listing(A, "Quiet loft", "Entire home/apt", 12_000, 2, "28801");
        d.listing(B, "Busy downtown studio", "Entire home/apt", 9_000, 2, "28801");
        d.listing(C, "Family farmhouse", "Entire home/apt", 25_000, 8, "28806");
        d.review(10_001, A, "Very quiet and peaceful at night, we slept great.");
        d.review(10_002, A, "Fast wifi, I worked remotely all week with video calls.");
        d.review(10_003, A, "Parking was easy, a private driveway right by the door.");
        d.review(10_004, A, "Spotless and cozy, the kitchen was well stocked.");
        d.review(10_005, A, "A little traffic noise on Friday night, but fine overall.");
        d.review(20_001, B, "Loud street, sirens and traffic sounds until 2am.");
        d.review(20_002, B, "No parking at all, we paid for a garage downtown.");
        d.review(20_003, B, "Hot tub on the roof was amazing.");
        d.review(20_004, B, "Wifi kept dropping during my calls.");
        d.review(30_001, C, "The kids loved the chickens and the fenced yard for our dog.");
        d.review(30_002, C, "Plenty of parking for three cars in the driveway.");
        d.review(30_003, C, "Peaceful countryside, only owls at night.");
    }

    /** Review ids that belong to the given listing, straight from the database. */
    java.util.Set<Long> reviewIdsOf(long listingId) {
        return new java.util.HashSet<>(jdbc.sql("SELECT id FROM reviews WHERE listing_id = :id")
                .param("id", listingId).query(Long.class).list());
    }
}
