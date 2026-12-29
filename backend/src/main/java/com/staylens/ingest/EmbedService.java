package com.staylens.ingest;

import com.staylens.ai.EmbeddingClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Backfills {@code reviews.embedding} where it is NULL. Batches of 100 redacted texts are embedded
 * on virtual threads, at most {@code concurrency} (default 4) in flight thanks to a semaphore.
 * Each batch is written as soon as it returns, with {@code AND embedding IS NULL}, so the job is
 * resumable: a rerun (after a crash, Ctrl-C or failed batch) only fills the gaps.
 */
@Service
public class EmbedService {

    private static final Logger log = LoggerFactory.getLogger(EmbedService.class);

    public static final int DEFAULT_BATCH_SIZE = 100;
    public static final int DEFAULT_CONCURRENCY = 4;
    /** text-embedding-3-small list price, USD per 1M input tokens. */
    public static final double USD_PER_MILLION_TOKENS = 0.02;
    /** Inputs are far below the 8,191-token model limit; this only guards against pathological rows. */
    static final int MAX_CHARS = 20_000;

    private final JdbcClient jdbc;
    private final EmbeddingClient client;

    public EmbedService(JdbcClient jdbc, EmbeddingClient client) {
        this.jdbc = jdbc;
        this.client = client;
    }

    public record Report(int pending, int embedded, int batches, int failedBatches, long totalTokens,
                         double estimatedCostUsd, long wallMillis, String client) {}

    private record Row(long id, String text) {}

    public Report embedMissing(int batchSize, int concurrency) {
        long t0 = System.nanoTime();
        List<Row> rows = jdbc.sql("SELECT id, comments_redacted FROM reviews WHERE embedding IS NULL ORDER BY id")
                .query((rs, n) -> new Row(rs.getLong(1), rs.getString(2)))
                .list();
        String clientName = client.getClass().getSimpleName();
        log.info("embed: {} reviews without an embedding; batch size {}, concurrency {}, client {} ({} dims)",
                rows.size(), batchSize, concurrency, clientName, client.dimensions());

        List<List<Row>> batches = new ArrayList<>();
        for (int i = 0; i < rows.size(); i += batchSize) {
            batches.add(rows.subList(i, Math.min(i + batchSize, rows.size())));
        }

        Semaphore inFlight = new Semaphore(concurrency);
        AtomicLong tokens = new AtomicLong();
        AtomicInteger embedded = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        AtomicInteger done = new AtomicInteger();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>(batches.size());
            for (List<Row> batch : batches) {
                futures.add(pool.submit(() -> {
                    try {
                        inFlight.acquire();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failed.incrementAndGet();
                        return;
                    }
                    try {
                        EmbeddingClient.EmbeddingBatch result = client.embed(
                                batch.stream().map(r -> truncate(r.text())).toList());
                        if (result.vectors().size() != batch.size()) {
                            throw new IllegalStateException("expected " + batch.size() + " vectors, got "
                                    + result.vectors().size());
                        }
                        embedded.addAndGet(write(batch, result.vectors()));
                        tokens.addAndGet(result.totalTokens());
                    } catch (RuntimeException e) {
                        failed.incrementAndGet();
                        // Only ids and the error class/message: never the review text.
                        log.error("embed: batch of {} starting at review id {} failed: {}",
                                batch.size(), batch.getFirst().id(), e.toString());
                    } finally {
                        inFlight.release();
                        int d = done.incrementAndGet();
                        if (d % 20 == 0 || d == batches.size()) {
                            log.info("embed: {}/{} batches done, {} reviews embedded, {} tokens",
                                    d, batches.size(), embedded.get(), tokens.get());
                        }
                    }
                }));
            }
            for (Future<?> f : futures) {
                try {
                    f.get();
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
            }
        }

        long wall = (System.nanoTime() - t0) / 1_000_000;
        double cost = tokens.get() * USD_PER_MILLION_TOKENS / 1_000_000.0;
        Report report = new Report(rows.size(), embedded.get(), batches.size(), failed.get(), tokens.get(),
                cost, wall, clientName);
        log.info("embed: embedded {} of {} reviews in {} batches ({} failed); total tokens {}; "
                        + "estimated cost ${} at ${}/1M tokens; wall time {} ms",
                report.embedded(), report.pending(), report.batches(), report.failedBatches(), report.totalTokens(),
                String.format("%.5f", cost), USD_PER_MILLION_TOKENS, wall);
        return report;
    }

    private int write(List<Row> batch, List<float[]> vectors) {
        StringBuilder sql = new StringBuilder(
                "UPDATE reviews r SET embedding = v.emb FROM (VALUES ");
        List<Object> params = new ArrayList<>(batch.size() * 2);
        for (int i = 0; i < batch.size(); i++) {
            float[] v = vectors.get(i);
            if (v.length != client.dimensions()) {
                throw new IllegalStateException("vector has " + v.length + " dims, expected " + client.dimensions());
            }
            if (i > 0) sql.append(',');
            sql.append("(CAST(? AS bigint), CAST(? AS vector))");
            params.add(batch.get(i).id());
            params.add(toVectorLiteral(v));
        }
        sql.append(") AS v(id, emb) WHERE r.id = v.id AND r.embedding IS NULL");
        return jdbc.sql(sql.toString()).params(params).update();
    }

    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 12);
        sb.append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    private static String truncate(String s) {
        return s.length() <= MAX_CHARS ? s : s.substring(0, MAX_CHARS);
    }
}
