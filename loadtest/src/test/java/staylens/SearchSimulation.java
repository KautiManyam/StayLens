package staylens;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.*;

import io.gatling.javaapi.core.FeederBuilder;
import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;
import java.time.Duration;

/**
 * 20 concurrent users (closed model) hammering POST /api/search in hybrid mode,
 * rotating through the 60 eval queries in data/eval/queries.json.
 *
 * <p>System properties (all optional):
 * <ul>
 *   <li>{@code baseUrl}  (default http://localhost:8080)</li>
 *   <li>{@code users}    concurrent users, default 20</li>
 *   <li>{@code duration} steady-state seconds, default 120</li>
 *   <li>{@code ramp}     ramp-up seconds, default 10</li>
 * </ul>
 */
public class SearchSimulation extends Simulation {

    private static final String BASE_URL = System.getProperty("baseUrl", "http://localhost:8080");
    private static final int USERS = Integer.getInteger("users", 20);
    private static final int DURATION_SECONDS = Integer.getInteger("duration", 120);
    private static final int RAMP_SECONDS = Integer.getInteger("ramp", 10);

    // queries.json is copied onto the test classpath from ../data/eval by the pom.
    private final FeederBuilder<Object> queries = jsonFile("queries.json").circular();

    private final HttpProtocolBuilder httpProtocol = http
            .baseUrl(BASE_URL)
            .acceptHeader("application/json")
            .contentTypeHeader("application/json")
            .userAgentHeader("staylens-gatling");

    private final ScenarioBuilder search = scenario("Hybrid search")
            .feed(queries)
            .exec(http("POST /api/search")
                    .post("/api/search")
                    .body(StringBody("{\"query\": #{query.jsonStringify()}, \"limit\": 10, \"mode\": \"hybrid\"}"))
                    .check(status().is(200)));

    {
        System.out.printf("SearchSimulation: baseUrl=%s users=%d ramp=%ds steady=%ds%n",
                BASE_URL, USERS, RAMP_SECONDS, DURATION_SECONDS);

        setUp(search.injectClosed(
                        rampConcurrentUsers(0).to(USERS).during(Duration.ofSeconds(RAMP_SECONDS)),
                        constantConcurrentUsers(USERS).during(Duration.ofSeconds(DURATION_SECONDS))))
                .protocols(httpProtocol)
                .slos(
                        slo.requests().successRatio().is(100),
                        // Always-true bounds: they exist so the SLO report prints the
                        // actual global p50 / p95 / p99 alongside the console stats table.
                        slo.requests().responseTime().percentile(50).gte(0),
                        slo.requests().responseTime().percentile(95).gte(0),
                        slo.requests().responseTime().percentile(99).gte(0));
    }
}
