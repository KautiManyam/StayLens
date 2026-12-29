package com.staylens.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * {@code ingest --listings=data/raw/listings.csv.gz --reviews=data/raw/reviews.csv.gz
 * [--max-listings=300] [--min-reviews=15] [--reviews-per-listing=60]}
 */
@Component
public class IngestCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IngestCommand.class);

    private final IngestService ingest;

    public IngestCommand(IngestService ingest) {
        this.ingest = ingest;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!CliArgs.isCommand(args, "ingest")) return;
        Path listings = Path.of(CliArgs.string(args, "listings", "data/raw/listings.csv.gz"));
        Path reviews = Path.of(CliArgs.string(args, "reviews", "data/raw/reviews.csv.gz"));
        for (Path p : new Path[]{listings, reviews}) {
            if (!Files.isReadable(p)) {
                throw new IllegalArgumentException("cannot read " + p.toAbsolutePath());
            }
        }
        var defaults = IngestService.Options.defaults();
        var opts = new IngestService.Options(
                CliArgs.integer(args, "max-listings", defaults.maxListings()),
                CliArgs.integer(args, "min-reviews", defaults.minReviews()),
                CliArgs.integer(args, "reviews-per-listing", defaults.reviewsPerListing()));
        log.info("ingest: listings={} reviews={} {}", listings, reviews, opts);
        IngestService.Report report = ingest.ingest(listings, reviews, opts);
        log.info("ingest done: {}", report);
    }
}
