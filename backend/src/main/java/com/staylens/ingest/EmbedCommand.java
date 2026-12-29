package com.staylens.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** {@code embed [--batch-size=100] [--concurrency=4]}: fills reviews.embedding where it is NULL. */
@Component
public class EmbedCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EmbedCommand.class);

    private final EmbedService embed;

    public EmbedCommand(EmbedService embed) {
        this.embed = embed;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!CliArgs.isCommand(args, "embed")) return;
        EmbedService.Report report = embed.embedMissing(
                CliArgs.integer(args, "batch-size", EmbedService.DEFAULT_BATCH_SIZE),
                CliArgs.integer(args, "concurrency", EmbedService.DEFAULT_CONCURRENCY));
        log.info("embed done: {}", report);
        if (report.failedBatches() > 0) {
            throw new IllegalStateException(report.failedBatches()
                    + " batch(es) failed; rerun `embed` to fill the remaining gaps");
        }
    }
}
