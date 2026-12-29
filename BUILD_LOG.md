# StayLens Build Log

Running record of what was built, decisions made, and every metric measured (with the exact command).

## Phase 0: Scaffold

- **Stack:** Java 21 (Temurin 21.0.9), Spring Boot 3.5.16, Maven 3.9.6, Postgres 16 + pgvector (`pgvector/pgvector:pg16`), Testcontainers (Boot-managed), Node 25 / Vite + React 18 + TS.
- **Data:** Inside Airbnb, Asheville NC, scrape of 2026-09-19 (`listings.csv.gz` 1.8 MB, `reviews.csv.gz` 35.8 MB), in `data/raw/` (gitignored).
- **Models:** embeddings `text-embedding-3-small` (1536 dims); chat `gpt-5.4-mini` in JSON mode (`response_format: json_object`), configurable via `openai.chat-model`.
- **Secrets:** `OPENAI_API_KEY` is read from the environment, or from a gitignored `.env` at the repo root (`spring.config.import: optional:file:.env[.properties]`). Never in code or config.
- **CLI mode:** `StayLensApplication` checks the first argument; `ingest`, `embed`, `index`, `eval` and `judge` run with `WebApplicationType.NONE` and exit, so the CLI never fights the web server for port 8080.
- **No key → fallback:** without a key, `AiConfig` wires `FakeEmbeddingClient` (deterministic, hash-based) and a chat client that fails fast, which `/ask` turns into an abstention. Tests always run this way (`@IntegrationTest` blanks the key).
- **Parallel builds:** `pom.xml` has `build.dir` (default `target/`), so `-Dbuild.dir=...` lets two builds run without clobbering each other.
- **Flyway** `outOfOrder: true` so `V2__vector_index.sql` can be added after the backfill.

Acceptance:
- `docker compose up -d --wait` → container healthy.
- `mvn -f backend spring-boot:run` → "Successfully applied 1 migration ... now at version v1", started in ~3 s.
- `curl localhost:8080/api/health` → `{"status":"ok"}`.
- `mvn -f backend verify` → `ApplicationBootTest` (2 tests) green against `pgvector/pgvector:pg16` via `asCompatibleSubstituteFor("postgres")`.

## Phase 6 (prep): eval query set

- `data/eval/queries.json`: 60 traveler queries (`q01`–`q60`, format `[{"id","query"}]`). Every theme was checked with grep against the full Asheville review text (`gzcat data/raw/reviews.csv.gz`, ~351k lines). Examples of hit counts: fenced 3.9k, toddler 898, remote work 485, steep driveway / gravel / AWD 547, no stairs / one level 129, EV charg 112, thin walls 129, chickens/goats 1.3k, French Broad 597, Montford/Haw Creek 856.
- The set is deliberately mixed so that FTS and vector results diverge:
  - keyword-style queries: `hot tub`, `firepit`, `EV charger`, `thin walls`, `tiny house`, `washer and dryer`, `blackout curtains`
  - paraphrases of the same needs: `somewhere I won't hear traffic at night`, `you can hear the upstairs neighbors walking around`, `didn't feel like we were sharing the place with anyone`, `is the road up to the house okay for a regular car in winter`
  - place names: Blue Ridge Parkway, River Arts District, Biltmore, West Asheville, Grove Park Inn, Montford, Black Mountain/Weaverville, the airport

## Phase 7 (prep): Load test, CI, Docker

**Load test:** `loadtest/` is a standalone Maven project.
- Versions: `io.gatling.highcharts:gatling-charts-highcharts` **3.17.0** and `io.gatling:gatling-maven-plugin` **4.23.0** (both the latest on Maven Central; they run together cleanly). Java 21.
- `staylens.SearchSimulation` uses a closed model: `rampConcurrentUsers(0→users)` over `ramp` s, then `constantConcurrentUsers(users)` for `duration` s. Each request is `POST /api/search` with `{"query": #{query.jsonStringify()}, "limit": 10, "mode": "hybrid"}`.
- Queries come from a circular `jsonFile("queries.json")` feeder. The pom adds `../data/eval/queries.json` as a test resource, so there is one source of truth.
- Properties: `-DbaseUrl` (default `http://localhost:8080`), `-Dusers` (20), `-Dduration` (120 s steady state), `-Dramp` (10 s).
- SLOs use the Gatling 3.17 `slos(...)` API, because `assertions(...)` is deprecated in 3.17. The success ratio must be 100%. Always-true `p50/p95/p99 >= 0` SLOs print the actual global percentiles. `gatling.conf` sets the console percentiles to 50/95/99/99.9.
- Validation:
  - `mvn -B -q -f loadtest test-compile` → exit 0.
  - Smoke run against a closed port (`mvn -f loadtest gatling:test -DbaseUrl=http://127.0.0.1:1 -Dduration=1 -Dramp=1 -Dusers=2`): the system properties were picked up, the feeder and EL worked, and the build failed on the 100% success SLO as expected (connection refused). No real load test has run yet.
- Cold run: restart the backend so the Caffeine embedding cache is empty, wait for `/api/health`, then run `mvn -f loadtest gatling:test -Dusers=20 -Dduration=120 -DbaseUrl=http://localhost:8080`.
- Warm run: the same command again against the same backend process, without a restart.
- Details are in `loadtest/README.md`. The HTML report goes to `loadtest/target/gatling/`.

**CI:** `.github/workflows/ci.yml` runs on push and pull_request, with `actions/checkout@v7`, `actions/setup-java@v6` and `actions/setup-node@v7` (the current majors).
- `backend`: Temurin 21 with the Maven cache; runs `mvn -B -f backend verify` (Testcontainers on the runner's Docker; `live` tests excluded by the pom; no secrets).
- `frontend`: Node 22 with the npm cache keyed on `frontend/package-lock.json`; runs `npm ci`, `npm run build` and `npm test` in `frontend/`.
- `loadtest-compile`: runs `mvn -B -f loadtest test-compile`.

**Docker:**
- `backend/Dockerfile` is multi-stage. It builds on `maven:3.9-eclipse-temurin-21` with `dependency:go-offline`, then `package -DskipTests`, and runs on `eclipse-temurin:21-jre` as a non-root user. `backend/.dockerignore` excludes `target/` and `.env*`.
- `docker-compose.yml` gains an `app` service under `profiles: ["app"]`. It builds `./backend`, waits for postgres to be healthy, sets `DB_URL=jdbc:postgresql://postgres:5432/staylens` plus `DB_USER` and `DB_PASSWORD`, passes `OPENAI_API_KEY: ${OPENAI_API_KEY:-}` from the environment, and publishes 8080. The postgres service is unchanged, and plain `docker compose up` still starts only postgres.
- Validated with `docker compose config` (services: postgres) and `docker compose --profile app config` (services: postgres, app). The image has not been built or run yet.
- Run it with `docker compose --profile app up -d --build`.

## Phase 5: Frontend

- **Stack:** Vite 6 + React 18.3 + TypeScript 5.8 (strict) + react-router-dom 6, plain CSS modules and one global stylesheet with design tokens (`src/styles/global.css`: spacing and type scale, colours, shadows, dark mode via `prefers-color-scheme`). No UI kit and no web fonts (system sans, with a serif stack for headings). `vite.config.ts` proxies `/api` to `http://localhost:8080`. `package-lock.json` is present, so CI can run `npm ci`.
- **API types:** `frontend/src/api.ts` mirrors `SearchApi`/`SearchMode`, `AskApi` and `ListingApi` field for field. `LocalDate` maps to a `"YYYY-MM-DD"` string, boxed types to `T | null`, and the mode to `'fts' | 'vector' | 'hybrid'`. A non-2xx response throws `ApiError(status, message, ProblemDetail)`, using `detail`, then `title`, then a fallback message. A 5xx with no JSON body, which is what the Vite proxy returns when the backend is down, says the backend looks unreachable.
- **Mock mode:** `VITE_MOCK=1` (or `npm run dev:mock`) serves typed sample data: 6 Asheville listings, keyword "search", and stitched answers with citations. Questions with no matching review words abstain, any query or question containing "error" returns a 5xx, and an unknown id returns 404. The mock module is loaded by dynamic import only when the flag is set, and the production bundle contains no mock data (checked by grep). A "Mock data" badge appears in the header while it is on.
- **Pages:** Search `/` has a search box, a filter bar fed by `/api/filters`, and a hybrid/keyword/semantic mode toggle. The search state lives in the URL (`?q=&mode=&maxPrice=&guests=&room=&hood=`), so the back button restores results, and visited searches are cached in memory. Result cards show 3 `<mark>` snippets with dates. Compare checkboxes allow at most 3 (the others are disabled at 3), and a sticky tray, kept in sessionStorage, links to `/compare?ids=`. Listing `/listing/:id` shows the photo with a fallback, facts, an amenities list, a collapsible description, and "Ask the reviews" with suggested questions. Numbered citation chips (buttons) scroll to the cited review, highlight it and move focus there. Abstention shows the exact SPEC text, and latency is shown subtly. Compare `/compare?ids=` takes one question and shows one column per listing (name, price and rating from `GET /api/listings/{id}`); its chips reveal `Citation.snippet` inline. All three pages have skeletons, error states with retry, and the empty state "No listings matched — try fewer filters". There is a 404 for unknown routes and listings.
- **XSS:** `src/lib/sanitize.ts` splits on exact `<mark>`/`</mark>` tags, escapes everything else, keeps existing character references (the backend pre-escapes), and balances the tags. `SnippetHtml.tsx` is the only `dangerouslySetInnerHTML` in the app. Review text, citation snippets and descriptions are rendered as plain text.
- **Verified** against the mock layer with headless Chrome at 1440px, 375px and in dark mode: search, compare selection limited to 3, listing page, ask, chip scrolls to and focuses the review, abstention, compare column snippets, the 404 page, the error state and the empty state. No console errors.

Commands:
- `npm --prefix frontend run build` → `tsc -b && vite build`, 0 TypeScript errors, about 206 kB JS (67 kB gzip) and 27 kB CSS.
- `npm --prefix frontend test` → vitest, `src/lib/sanitize.test.ts` 12/12 passed. It covers `<img src=x onerror=alert(1)>`, `<mark onclick=…>`, `<mark >` and `<mark/onclick>`, a tag split around a mark, script and svg tags, and entity preservation.
- `npm --prefix frontend run dev` → `curl localhost:5173` returned 200 and the StayLens `<title>`. The server was stopped afterwards.
- The backend was not running (`curl localhost:8080/api/health` → connection refused), so the proxied `POST /api/search` returned HTTP 500 from the Vite proxy. The UI shows its "server unavailable" error state for that.
