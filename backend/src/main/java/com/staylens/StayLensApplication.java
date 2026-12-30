package com.staylens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cache.annotation.EnableCaching;

import java.util.Set;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableCaching
public class StayLensApplication {

    /** First-argument commands that run as a one-shot CLI instead of the web server. */
    public static final Set<String> CLI_COMMANDS = Set.of("ingest", "embed", "index", "eval", "judge", "questions", "tune", "hard");

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(StayLensApplication.class);
        boolean cli = args.length > 0 && CLI_COMMANDS.contains(args[0]);
        if (cli) {
            app.setWebApplicationType(WebApplicationType.NONE);
        }
        var ctx = app.run(args);
        if (cli) {
            System.exit(SpringApplication.exit(ctx));
        }
    }
}
