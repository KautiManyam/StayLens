# StayLens load test (Gatling, Java DSL)

`SearchSimulation` puts a closed-model load on `POST /api/search`. It ramps up to 20 concurrent users over 10 s, then holds 20 for a steady state (120 s by default). Each request sends

```json
{"query": "<next of the 60 queries in ../data/eval/queries.json>", "limit": 10, "mode": "hybrid"}
```

The queries rotate through a circular feeder. The pom copies `../data/eval/queries.json` onto the test classpath, so run every command from the repo root with `-f loadtest`, or from inside `loadtest/`.

- Versions: `io.gatling.highcharts:gatling-charts-highcharts` 3.17.0, `io.gatling:gatling-maven-plugin` 4.23.0, Java 21.
- SLOs: the success ratio must be 100% (any non-200 fails the build). The global p50, p95 and p99 are printed as `[OK] all requests: pNN response time >= 0 ms (actual X ms)`. They also appear in the console stats table (percentiles 50/95/99/99.9, set in `src/test/resources/gatling.conf`).
- The HTML report goes to `loadtest/target/gatling/searchsimulation-<timestamp>/index.html`.

## Parameters (system properties)

| Property | Default | Meaning |
|---|---|---|
| `baseUrl` | `http://localhost:8080` | Backend base URL |
| `users` | `20` | Concurrent users during the steady state |
| `duration` | `120` | Steady-state seconds |
| `ramp` | `10` | Ramp-up seconds (0 → `users`) |

## Compile only (what CI runs)

```bash
mvn -B -f loadtest test-compile
```

## Cold run (empty embedding cache)

Query embeddings and repeated searches are cached in Caffeine inside the backend process. A cold run therefore needs a freshly started backend. Restart it, wait until it is healthy, and run the load straight away:

```bash
docker compose up -d --wait                       # postgres + pgvector
# stop any running backend (Ctrl-C in its terminal), then start a fresh one:
mvn -f backend spring-boot:run                    # terminal 1: leave running
# terminal 2:
until curl -sf localhost:8080/api/health >/dev/null; do sleep 1; done
mvn -f loadtest gatling:test -Dusers=20 -Dduration=120 -DbaseUrl=http://localhost:8080
```

Within the first pass, each of the 60 distinct queries makes one embedding call to OpenAI, so the cold p95/p99 include those round trips.

## Warm run (embedding cache populated)

Leave the same backend running, without a restart, and run it again. All 60 query embeddings are now cached:

```bash
mvn -f loadtest gatling:test -Dusers=20 -Dduration=120 -DbaseUrl=http://localhost:8080
```

Record p50, p95 and p99 from both runs in `BUILD_LOG.md` (Phase 7), with the exact command used.

Note: without `OPENAI_API_KEY` the backend uses a deterministic fake embedding client. Load numbers taken that way leave out OpenAI latency, so record which mode was used.
