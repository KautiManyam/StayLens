package com.staylens.search;

import com.staylens.search.SearchApi.Filters;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Review-level hybrid retrieval: Postgres full-text ranks and pgvector cosine ranks fused with
 * reciprocal rank fusion (k = 60) in a single SQL statement.
 *
 * <p>Two scopes:
 * <ul>
 *   <li><b>Global</b> (search): listing filters are applied <i>inside</i> both CTEs, so a filter
 *       never starves the candidate pool. The vector CTE uses the HNSW index with pgvector's
 *       iterative scan, so filtered queries still return {@code depth} rows.</li>
 *   <li><b>Listing</b> (ask): the listing's reviews (at most ~60) are materialised first and
 *       scanned exactly. The listing scope is enforced here in SQL, never left to the model.</li>
 * </ul>
 */
@Repository
public class HybridSearchRepository {

    /** Standard RRF constant. */
    public static final int RRF_K = 60;

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;

    public HybridSearchRepository(JdbcClient jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    /** One fused review. ftsRank / vecRank are 1-based, null when that ranking didn't return it. */
    public record RankedReview(long reviewId, long listingId, double rrf,
                               Integer ftsRank, Integer vecRank, Double distance) {}

    public sealed interface Scope {
        record Global(Filters filters) implements Scope {}
        record Listing(long listingId) implements Scope {}
    }

    /**
     * @param qvec  query embedding as a pgvector literal ("[0.1,...]"); required unless mode == FTS
     * @param depth how many candidates each ranking contributes before fusion
     * @param limit max fused reviews returned, best first
     */
    public List<RankedReview> rank(String query, String qvec, SearchMode mode, Scope scope, int depth, int limit) {
        return rank(query, qvec, mode, scope, depth, limit, Fusion.STANDARD);
    }

    /**
     * Weighted RRF: score = wFts / (k + ftsRank) + wVec / (k + vecRank). {@link Fusion#STANDARD} is
     * plain RRF (k = 60, equal weights).
     */
    public record Fusion(int k, double wFts, double wVec) {
        public static final Fusion STANDARD = new Fusion(RRF_K, 1.0, 1.0);
    }

    public List<RankedReview> rank(String query, String qvec, SearchMode mode, Scope scope, int depth, int limit,
                                   Fusion fusion) {
        boolean useFts = mode != SearchMode.VECTOR;
        boolean useVec = mode != SearchMode.FTS;
        if (useVec && qvec == null) {
            throw new IllegalArgumentException("vector mode needs a query vector");
        }

        Map<String, Object> params = new HashMap<>();
        params.put("query", query);
        params.put("depth", depth);
        params.put("limit", limit);
        if (useVec) params.put("qvec", qvec);

        String source;   // the review rows each CTE ranks over
        String prelude;  // extra CTEs placed before fts/vec
        switch (scope) {
            case Scope.Listing l -> {
                params.put("listingId", l.listingId());
                // MATERIALIZED: forces an exact scan of just this listing's reviews instead of a
                // post-filtered HNSW scan that could return fewer than k rows.
                prelude = """
                        scoped AS MATERIALIZED (
                          SELECT id, listing_id, tsv, embedding FROM reviews WHERE listing_id = :listingId
                        ),
                        """;
                source = "scoped";
            }
            case Scope.Global g -> {
                prelude = "";
                source = "reviews";
                String where = filterSql(g.filters(), params);
                if (!where.isEmpty()) {
                    prelude = "allowed AS MATERIALIZED (SELECT id FROM listings WHERE " + where + "),\n";
                    source = "(SELECT r.* FROM reviews r JOIN allowed a ON a.id = r.listing_id)";
                }
            }
        }

        StringBuilder sql = new StringBuilder("WITH q AS (SELECT staylens_or_tsquery(:query) AS tsq),\n");
        sql.append(prelude);
        List<String> parts = new ArrayList<>();
        if (useFts) {
            sql.append("""
                    fts AS (
                      SELECT r.id, r.listing_id,
                             ROW_NUMBER() OVER (ORDER BY ts_rank(r.tsv, q.tsq, 1) DESC, r.id) AS rnk,
                             NULL::float8 AS dist
                      FROM %s r, q
                      WHERE r.tsv @@ q.tsq
                      ORDER BY rnk LIMIT :depth
                    ),
                    """.formatted(source));
            parts.add("SELECT id, listing_id, rnk, 'f' AS src, dist FROM fts");
        }
        if (useVec) {
            sql.append("""
                    vec_raw AS (
                      SELECT r.id, r.listing_id, r.embedding <=> CAST(:qvec AS vector) AS dist
                      FROM %s r
                      WHERE r.embedding IS NOT NULL
                      ORDER BY r.embedding <=> CAST(:qvec AS vector)
                      LIMIT :depth
                    ),
                    vec AS (
                      SELECT id, listing_id, ROW_NUMBER() OVER (ORDER BY dist, id) AS rnk, dist FROM vec_raw
                    ),
                    """.formatted(source));
            parts.add("SELECT id, listing_id, rnk, 'v' AS src, dist FROM vec");
        }
        sql.append("""
                fused AS (
                  SELECT id, listing_id,
                         SUM(CASE WHEN src = 'f' THEN %s ELSE %s END / (%d + rnk)) AS rrf,
                         MIN(rnk) FILTER (WHERE src = 'f')::int AS fts_rank,
                         MIN(rnk) FILTER (WHERE src = 'v')::int AS vec_rank,
                         MIN(dist)                          AS dist
                  FROM (%s) u
                  GROUP BY id, listing_id
                )
                SELECT * FROM fused ORDER BY rrf DESC, id LIMIT :limit
                """.formatted(Double.toString(fusion.wFts()), Double.toString(fusion.wVec()), fusion.k(),
                String.join(" UNION ALL ", parts)));

        return tx.execute(status -> {
            if (useVec && scope instanceof Scope.Global) {
                // HNSW returns at most ef_search rows (default 40) and drops rows that fail a
                // filter; iterative scan keeps searching until `depth` rows are found.
                jdbc.sql("SET LOCAL hnsw.ef_search = " + Math.max(depth, 100)).update();
                jdbc.sql("SET LOCAL hnsw.iterative_scan = relaxed_order").update();
                // 1536-dim vectors are TOASTed, and the planner doesn't charge for detoasting, so it
                // wrongly prefers a seq scan (~250 ms) over HNSW (~10-40 ms) on this table size.
                jdbc.sql("SET LOCAL enable_seqscan = off").update();
            }
            return jdbc.sql(sql.toString())
                    .params(params)
                    .query((rs, i) -> new RankedReview(
                            rs.getLong("id"),
                            rs.getLong("listing_id"),
                            rs.getDouble("rrf"),
                            (Integer) rs.getObject("fts_rank", Integer.class),
                            (Integer) rs.getObject("vec_rank", Integer.class),
                            (Double) rs.getObject("dist", Double.class)))
                    .list();
        });
    }

    private static String filterSql(Filters f, Map<String, Object> params) {
        if (f == null) return "";
        List<String> clauses = new ArrayList<>();
        if (f.maxPriceCents() != null) {
            clauses.add("price_cents <= :maxPriceCents");
            params.put("maxPriceCents", f.maxPriceCents());
        }
        if (f.minGuests() != null) {
            clauses.add("accommodates >= :minGuests");
            params.put("minGuests", f.minGuests());
        }
        if (f.roomType() != null && !f.roomType().isBlank()) {
            clauses.add("room_type = :roomType");
            params.put("roomType", f.roomType());
        }
        if (f.neighbourhood() != null && !f.neighbourhood().isBlank()) {
            clauses.add("neighbourhood = :neighbourhood");
            params.put("neighbourhood", f.neighbourhood());
        }
        return String.join(" AND ", clauses);
    }

    /** A review's text for display: highlight = HTML-safe snippet with only &lt;mark&gt; tags. */
    public record Snippet(long reviewId, long listingId, LocalDate date, String snippetHtml, String text) {}

    private static final char START = '\u0001';
    private static final char STOP = '\u0002';
    private static final String HEADLINE_OPTS =
            "StartSel=\"" + START + "\", StopSel=\"" + STOP + "\", MaxWords=40, MinWords=18, "
                    + "MaxFragments=2, FragmentDelimiter=\" … \"";

    /**
     * Highlighted snippets via ts_headline. Reviews that matched no query term (vector-only hits)
     * get their first 200 characters instead.
     */
    public Map<Long, Snippet> snippets(String query, List<Long> reviewIds) {
        if (reviewIds.isEmpty()) return Map.of();
        Map<Long, Snippet> out = new HashMap<>();
        jdbc.sql("""
                        WITH q AS (SELECT staylens_or_tsquery(:query) AS tsq)
                        SELECT r.id, r.listing_id, r.review_date, r.comments_redacted AS text,
                               coalesce(r.tsv @@ q.tsq, false) AS matched,
                               CASE WHEN r.tsv @@ q.tsq
                                    THEN ts_headline('english', r.comments_redacted, q.tsq, :opts) END AS hl
                        FROM reviews r, q
                        WHERE r.id IN (:ids)
                        """)
                .param("query", query)
                .param("opts", HEADLINE_OPTS)
                .param("ids", reviewIds)
                .query((rs, i) -> {
                    String text = rs.getString("text");
                    String html = rs.getBoolean("matched") && rs.getString("hl") != null
                            ? markup(rs.getString("hl"))
                            : Html.escape(truncate(text, 200));
                    var date = rs.getObject("review_date", LocalDate.class);
                    return new Snippet(rs.getLong("id"), rs.getLong("listing_id"), date, html, text);
                })
                .list()
                .forEach(s -> out.put(s.reviewId(), s));
        return out;
    }

    /** Escape everything, then turn the sentinel characters into the only allowed tags. */
    static String markup(String headline) {
        return Html.escape(headline)
                .replace(String.valueOf(START), "<mark>")
                .replace(String.valueOf(STOP), "</mark>")
                // ts_headline fragments can start right after a "[", leaving "HOST]"; restore it.
                .replaceAll("(?<!\\[)\\b(GUEST|HOST|NAME|EMAIL|PHONE|URL|ADDRESS)]", "[$1]");
    }

    static String truncate(String text, int max) {
        String clean = text.replace(START, ' ').replace(STOP, ' ').strip();
        if (clean.length() <= max) return clean;
        int cut = clean.lastIndexOf(' ', max);
        return clean.substring(0, cut > max / 2 ? cut : max).stripTrailing() + "…";
    }
}
