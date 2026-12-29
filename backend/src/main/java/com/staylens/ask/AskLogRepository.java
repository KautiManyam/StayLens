package com.staylens.ask;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class AskLogRepository {

    private final JdbcClient jdbc;

    public AskLogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void log(long listingId, String question, boolean abstained,
                    List<Long> citedIds, List<Long> droppedIds, long latencyMs) {
        jdbc.sql("""
                        INSERT INTO ask_log (listing_id, question, abstained, cited_ids, dropped_ids, latency_ms)
                        VALUES (:listing, :question, :abstained, :cited, :dropped, :latency)""")
                .param("listing", listingId)
                .param("question", question)
                .param("abstained", abstained)
                .param("cited", citedIds.toArray(Long[]::new))
                .param("dropped", droppedIds.toArray(Long[]::new))
                .param("latency", (int) latencyMs)
                .update();
    }
}
