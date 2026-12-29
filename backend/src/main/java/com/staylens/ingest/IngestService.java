package com.staylens.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Loads Inside Airbnb listings and reviews: selects listings, selects reviews, redacts PII and
 * batch-inserts. Raw review text exists only in memory between parsing and redaction; it is never
 * written to the database or to logs.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    public static final int BATCH_SIZE = 500;

    private static final CSVFormat CSV = CSVFormat.DEFAULT.builder()
            .setHeader().setSkipHeaderRecord(true).build();

    /** Airbnb's auto-posted review when a host cancels ("The host canceled this reservation 5 days before arrival..."). */
    private static final Pattern AUTO_REVIEW = Pattern.compile(
            "(?is)^\\s*the (host|reservation) (canceled|cancelled|was canceled|was cancelled)\\b.*|.*\\bthis is an automated posting\\b.*");

    private final JdbcClient jdbc;
    private final Redactor redactor;
    private final ObjectMapper json = new ObjectMapper();

    public IngestService(JdbcClient jdbc) {
        this.jdbc = jdbc;
        this.redactor = Redactor.fromClasspath();
    }

    public record Options(int maxListings, int minReviews, int reviewsPerListing) {
        public static Options defaults() {
            return new Options(300, 15, 60);
        }
    }

    public record Report(
            int listingsRead, int listingsWithEnoughReviews, int listingsEnglish, int listingsSelected,
            int listingsInserted,
            long reviewRowsRead, long reviewsForSelected, long skippedEmpty, long skippedAuto,
            long skippedNonEnglish, int reviewsSelected, int reviewsInserted,
            Map<Redactor.Type, Long> redactionsByType, long redactionsTotal, int reviewsWithRedactions) {}

    record ListingRow(long id, String name, String description, String neighbourhood, String roomType,
                      Integer priceCents, Integer accommodates, BigDecimal bedrooms, BigDecimal rating,
                      Integer reviewCount, Double latitude, Double longitude, String pictureUrl,
                      String[] amenities, String hostName) {}

    /** A selected review before redaction. Holds raw text: never log or persist this record. */
    private record Candidate(long id, long listingId, LocalDate date, String reviewerName, String plainText) {}

    private record ReviewRow(long id, long listingId, LocalDate date, String redacted, int redactionCount) {}

    public Report ingest(Path listingsCsv, Path reviewsCsv, Options opts) throws IOException {
        long t0 = System.nanoTime();

        // ---- 1. listings ----
        int read = 0, enough = 0, english = 0;
        List<ListingRow> eligible = new ArrayList<>();
        try (CSVParser parser = CSV.parse(open(listingsCsv))) {
            for (CSVRecord rec : parser) {
                read++;
                Integer reviews = parseInt(rec.get("number_of_reviews"));
                if (reviews == null || reviews < opts.minReviews()) continue;
                enough++;
                String description = HtmlText.toPlainText(rec.get("description"));
                if (!LanguageDetector.isEnglish(description)) continue;
                english++;
                eligible.add(toListing(rec, description, reviews));
            }
        }
        eligible.sort(Comparator.comparing(ListingRow::reviewCount).reversed().thenComparingLong(ListingRow::id));
        List<ListingRow> selected = eligible.subList(0, Math.min(opts.maxListings(), eligible.size()));
        Map<Long, ListingRow> byId = new HashMap<>();
        for (ListingRow l : selected) byId.put(l.id(), l);
        log.info("Listings: read={}, number_of_reviews>={}: {}, with English description: {}, selected: {}",
                read, opts.minReviews(), enough, english, selected.size());

        // ---- 2. reviews: keep the N most recent eligible reviews per selected listing ----
        Comparator<Candidate> oldestFirst = Comparator
                .comparing(Candidate::date, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparingLong(Candidate::id);
        Map<Long, PriorityQueue<Candidate>> recent = new HashMap<>();
        long rows = 0, forSelected = 0, empty = 0, auto = 0, nonEnglish = 0;
        try (CSVParser parser = CSV.parse(open(reviewsCsv))) {
            for (CSVRecord rec : parser) {
                rows++;
                Long listingId = parseLong(rec.get("listing_id"));
                if (listingId == null || !byId.containsKey(listingId)) continue;
                forSelected++;
                String text = HtmlText.toPlainText(rec.get("comments"));
                if (text.isBlank()) { empty++; continue; }
                if (AUTO_REVIEW.matcher(text).matches()) { auto++; continue; }
                if (!LanguageDetector.isEnglish(text)) { nonEnglish++; continue; }
                Long id = parseLong(rec.get("id"));
                if (id == null) continue;
                Candidate c = new Candidate(id, listingId, parseDate(rec.get("date")), rec.get("reviewer_name"), text);
                PriorityQueue<Candidate> q = recent.computeIfAbsent(listingId, k -> new PriorityQueue<>(oldestFirst));
                q.add(c);
                if (q.size() > opts.reviewsPerListing()) q.poll();
            }
        }

        // ---- 3. redact ----
        List<ReviewRow> reviewRows = new ArrayList<>();
        EnumMap<Redactor.Type, Long> byType = new EnumMap<>(Redactor.Type.class);
        for (Redactor.Type t : Redactor.Type.values()) byType.put(t, 0L);
        long redactionsTotal = 0;
        int withRedactions = 0;
        for (PriorityQueue<Candidate> q : recent.values()) {
            for (Candidate c : q) {
                Redactor.Result r = redactor.redact(c.plainText(), c.reviewerName(), byId.get(c.listingId()).hostName());
                r.counts().forEach((type, n) -> byType.merge(type, (long) n, Long::sum));
                redactionsTotal += r.total();
                if (r.total() > 0) withRedactions++;
                reviewRows.add(new ReviewRow(c.id(), c.listingId(), c.date(), r.text(), r.total()));
            }
        }
        reviewRows.sort(Comparator.comparingLong(ReviewRow::listingId).thenComparingLong(ReviewRow::id));
        log.info("Reviews: rows read={}, for selected listings={}, skipped empty={}, auto-generated={}, non-English={}, selected={}",
                rows, forSelected, empty, auto, nonEnglish, reviewRows.size());
        log.info("Redactions: total={} in {} reviews, by type={}", redactionsTotal, withRedactions, byType);

        // ---- 4. insert ----
        int listingsInserted = insertListings(selected);
        int reviewsInserted = insertReviews(reviewRows);
        log.info("Inserted {} listings and {} reviews (ON CONFLICT DO NOTHING) in {} ms",
                listingsInserted, reviewsInserted, (System.nanoTime() - t0) / 1_000_000);

        return new Report(read, enough, english, selected.size(), listingsInserted,
                rows, forSelected, empty, auto, nonEnglish, reviewRows.size(), reviewsInserted,
                Collections.unmodifiableMap(byType), redactionsTotal, withRedactions);
    }

    // ------------------------------------------------------------------------------------------

    private ListingRow toListing(CSVRecord rec, String description, int reviews) {
        return new ListingRow(
                Long.parseLong(rec.get("id").strip()),
                nameOrDefault(rec),
                description,
                blankToNull(rec.get("neighbourhood_cleansed")),
                blankToNull(rec.get("room_type")),
                parsePriceCents(rec.get("price")),
                parseInt(rec.get("accommodates")),
                parseDecimal(rec.get("bedrooms")),
                parseDecimal(rec.get("review_scores_rating")),
                reviews,
                parseDouble(rec.get("latitude")),
                parseDouble(rec.get("longitude")),
                blankToNull(rec.get("picture_url")),
                parseAmenities(rec.get("amenities")),
                blankToNull(rec.get("host_name")));
    }

    private int insertListings(List<ListingRow> listings) {
        int inserted = 0;
        for (int from = 0; from < listings.size(); from += BATCH_SIZE) {
            List<ListingRow> batch = listings.subList(from, Math.min(from + BATCH_SIZE, listings.size()));
            StringBuilder sql = new StringBuilder("""
                    INSERT INTO listings (id, name, description, neighbourhood, room_type, price_cents,
                      accommodates, bedrooms, rating, review_count, latitude, longitude, picture_url, amenities)
                    VALUES """);
            List<Object> params = new ArrayList<>(batch.size() * 14);
            for (int i = 0; i < batch.size(); i++) {
                if (i > 0) sql.append(',');
                sql.append("(?,?,?,?,?,?,?,?,?,?,?,?,?,CAST(? AS text[]))");
                ListingRow l = batch.get(i);
                params.add(l.id());
                params.add(l.name());
                params.add(text(l.description()));
                params.add(text(l.neighbourhood()));
                params.add(text(l.roomType()));
                params.add(new SqlParameterValue(Types.INTEGER, l.priceCents()));
                params.add(new SqlParameterValue(Types.INTEGER, l.accommodates()));
                params.add(new SqlParameterValue(Types.NUMERIC, l.bedrooms()));
                params.add(new SqlParameterValue(Types.NUMERIC, l.rating()));
                params.add(new SqlParameterValue(Types.INTEGER, l.reviewCount()));
                params.add(new SqlParameterValue(Types.DOUBLE, l.latitude()));
                params.add(new SqlParameterValue(Types.DOUBLE, l.longitude()));
                params.add(text(l.pictureUrl()));
                params.add(l.amenities());
            }
            sql.append(" ON CONFLICT (id) DO NOTHING");
            inserted += jdbc.sql(sql.toString()).params(params).update();
        }
        return inserted;
    }

    private int insertReviews(List<ReviewRow> reviews) {
        int inserted = 0;
        for (int from = 0; from < reviews.size(); from += BATCH_SIZE) {
            List<ReviewRow> batch = reviews.subList(from, Math.min(from + BATCH_SIZE, reviews.size()));
            StringBuilder sql = new StringBuilder(
                    "INSERT INTO reviews (id, listing_id, review_date, comments_redacted, redaction_count) VALUES ");
            List<Object> params = new ArrayList<>(batch.size() * 5);
            for (int i = 0; i < batch.size(); i++) {
                if (i > 0) sql.append(',');
                sql.append("(?,?,?,?,?)");
                ReviewRow r = batch.get(i);
                params.add(r.id());
                params.add(r.listingId());
                params.add(new SqlParameterValue(Types.DATE, r.date() == null ? null : java.sql.Date.valueOf(r.date())));
                params.add(r.redacted());
                params.add(r.redactionCount());
            }
            sql.append(" ON CONFLICT (id) DO NOTHING");
            inserted += jdbc.sql(sql.toString()).params(params).update();
        }
        return inserted;
    }

    private static SqlParameterValue text(String s) {
        return new SqlParameterValue(Types.VARCHAR, s);
    }

    /** Opens a CSV, transparently gunzipping when the file starts with the gzip magic bytes. */
    static Reader open(Path path) throws IOException {
        InputStream in = new BufferedInputStream(Files.newInputStream(path), 1 << 16);
        in.mark(2);
        int b1 = in.read(), b2 = in.read();
        in.reset();
        if (b1 == 0x1f && b2 == 0x8b) {
            in = new GZIPInputStream(in, 1 << 16);
        }
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    static Integer parsePriceCents(String raw) {
        if (raw == null) return null;
        String s = raw.replace("$", "").replace(",", "").strip();
        if (s.isEmpty()) return null;
        try {
            return new BigDecimal(s).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    String[] parseAmenities(String raw) {
        if (raw == null || raw.isBlank()) return new String[0];
        try {
            String[] items = json.readValue(raw, String[].class);
            List<String> out = new ArrayList<>(items.length);
            for (String item : items) {
                if (item != null && !item.isBlank()) out.add(item.strip());
            }
            return out.toArray(String[]::new);
        } catch (IOException e) {
            return new String[0];
        }
    }

    private static String nameOrDefault(CSVRecord rec) {
        String name = HtmlText.toPlainText(rec.get("name"));
        return name.isBlank() ? "Listing " + rec.get("id").strip() : name;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    static Integer parseInt(String s) {
        s = blankToNull(s);
        if (s == null) return null;
        try {
            return new BigDecimal(s).intValue();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long parseLong(String s) {
        s = blankToNull(s);
        if (s == null) return null;
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal parseDecimal(String s) {
        s = blankToNull(s);
        if (s == null) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double parseDouble(String s) {
        s = blankToNull(s);
        if (s == null) return null;
        try {
            return Double.parseDouble(s.toLowerCase(Locale.ROOT));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate parseDate(String s) {
        s = blankToNull(s);
        if (s == null) return null;
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
