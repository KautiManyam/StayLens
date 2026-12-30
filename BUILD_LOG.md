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

## Phase 1: Ingestion + PII redaction

Built (`com.staylens.ingest`):
- `IngestCommand` is an `ApplicationRunner` that only acts when the first non-option arg is `ingest`. Options: `--listings`, `--reviews`, `--max-listings` (300), `--min-reviews` (15), `--reviews-per-listing` (60).
- `IngestService` streams both CSVs with commons-csv (`CSVFormat.DEFAULT` + header; it detects gzip from the magic bytes, so `.csv` or `.csv.gz` both work).
  - **Listings:** keeps `number_of_reviews >= 15` with an English description, then the top 300 by `number_of_reviews` (ties broken by id). `price` "$1,234.00" becomes cents, `amenities` is parsed with Jackson into `TEXT[]`, the name and description are stripped of HTML, and `neighbourhood` comes from `neighbourhood_cleansed`.
  - **Reviews:** keeps reviews for the selected listings and skips empty, auto-generated ("The host canceled…"/"automated posting") and non-English ones. A bounded min-heap per listing keeps the 60 most recent (by date, then id).
  - **Insert:** multi-row `INSERT … ON CONFLICT (id) DO NOTHING` through `JdbcClient`, 500 rows per statement. Raw text lives only in memory between parsing and redaction. Logs show counts only.
- `HtmlText` turns `<br/>`/`<p>` into newlines, drops other tags and unescapes named and numeric entities.
- `LanguageDetector` (pure Java): checks the share of Latin script, then the share of English function words plus about 200 common English review words. Short telegraphic reviews like "Great location, super clean" have almost no function words, so the review words are needed for those. The English count must beat ES/FR/DE/IT/PT/NL function-word lists, which have English homographs such as "a", "in" and "is" removed.
- `Redactor` (pure Java, no network, immutable), passes in order:
  1. `[EMAIL]`, including the `(at)`/`dot` forms.
  2. `[URL]`: http(s), www., bare domains.
  3. `[PHONE]`: NANP in all common formats, international `+CC …`, and 7-digit local numbers.
  4. `[ADDRESS]`: number + capitalised street name + street type, optional Apt/Unit, plus PO Box.
  5. The review's `reviewer_name` becomes `[GUEST]` and the listing's `host_name` becomes `[HOST]`. Matching is case-insensitive on whole words, with these rules:
     - Multi-person hosts ("Jim And Pam", "Jen & AJ") are split.
     - Company hosts ("Blue Ridge Getaways") are matched only as a whole phrase, so "Blue Ridge Parkway" survives.
     - Hosts named like common lower-case words (Will, Pat, Drew…) match only when capitalised.
     - Contractions ("Don't") are never names.
  6. `[NAME]`: any capitalised word in `first_names.txt`.
- Resource word lists:
  - `first_names.txt`: exactly 5,000 names, the top US given names by cumulative popularity in SSA baby-name data 1880–2008 (public domain, via github.com/hadley/data-baby-names). SSA artefacts like "Unknown", "Infant" and "Baby" were removed.
  - `name_common_words.txt`: 270 first names that are also common words, months, places or brands (Grace, May, Will, Rose, Summer, Bill, Queen, King, West, River, Charlotte, Haywood, French, Helene…). These are never redacted on their own, only with a strong cue: "host Will", "Thanks, Grace!", "Mr. King", or "[NAME] and Rose". Sentence-initial common words are also skipped.
  - `name_protected_phrases.txt`: place and brand phrases whose words are never `[NAME]` (Trader Joe's, Max Patch, Harris Teeter, Sierra Nevada, Warren Wilson, Wes Anderson…).
- **Tuning was data-driven but text-free.** An offline audit tool (in the scratchpad, not shipped) printed only aggregate word counts. It showed which capitalised name-words were redacted and kept across all 154,864 English reviews of the 300 listings. It found false positives like Haywood (Rd), French (Broad), Harris (Teeter), Helene (the 2024 hurricane), January, Arden and Fletcher, which were added to the lists above. A second audit found the first language detector was rejecting about 1,250 short telegraphic English reviews. The fix took rejections from 2,043 to 792, and the remaining rejections are dominated by es/de/fr words.

Run: `mvn -f backend spring-boot:run -Dspring-boot.run.arguments="ingest --listings=data/raw/listings.csv.gz --reviews=data/raw/reviews.csv.gz --max-listings=300"` (about 23 s). The local DB was truncated once before the final run so that every row uses the final redactor.
- **Listings:** 2,865 read → 2,067 with ≥15 reviews → 2,022 with an English description → **300 selected and inserted**. 281 have a price; they average 47 amenities.
- **Reviews:** 351,068 rows read → 156,907 for the selected listings. Skipped: 0 empty, 0 auto-generated (this scrape contains none; `grep -ci "automated posting"` = 0), 792 non-English. **18,000 selected and inserted, exactly 60 for each of the 300 listings** (dates 2019-08-26 … 2026-09-19).
  - **This is above the SPEC's 10,000–14,000 target and was not tuned.** Every top-300 listing has far more than 60 English reviews (`number_of_reviews` ranges from 331 to 1,588), so 300 × 60 = 18,000 is the deterministic result of the SPEC's own rules. To land in range you would need, for example, `--reviews-per-listing=40` (12,000).
- **Redactions:** 9,481 total in 6,599 reviews. By type: HOST 8,121, NAME 1,294, GUEST 65, ADDRESS 1, EMAIL 0, URL 0, PHONE 0. Inside Airbnb or Airbnb already strips contact details from reviews; across the full file, the contact-detail patterns found almost nothing.
- **PII scan on the real DB** (the same SQL as the integration test), run with `docker exec staylens-postgres psql -U staylens -d staylens -c "…"`:
  - `SELECT count(*) FROM reviews WHERE comments_redacted ~ '@[A-Za-z0-9-]+\.[A-Za-z]{2,}'` → **0**
  - `SELECT count(*) FROM reviews WHERE comments_redacted ~ '\(?[0-9]{3}\)?[-. ]?[0-9]{3}[-. ]?[0-9]{4}'` → **0**
  - `… ~* '(https?://|www\.)'` → **0**
  - Rows containing `[HOST]`: 6,220. `[NAME]`: 1,066. `[GUEST]`: 62.
- Re-running `ingest` is idempotent: 0 inserted, as asserted in the test.

Tests: `mvn -f backend test -Dtest='RedactorTest,LanguageDetectorTest,HtmlTextTest,IngestServiceTest,EmbedServiceTest' -Dsurefire.failIfNoSpecifiedTests=false` → all green (69 tests).
- `RedactorTest`: 46 cases, covering names, host/guest variants, emails, phones, URLs and addresses. 16 false-positive cases stay unchanged, including "Grace period…", "May was lovely…", "Will definitely return!", "Rose garden…", "Summer…", "Bill for…", "King bed", "Trader Joe's", "West Asheville", "Charlotte and Raleigh" and "Mount Mitchell".
- `IngestServiceTest` (`@IntegrationTest`): ingests `src/test/resources/fixtures/listings.csv` and `reviews.csv.gz`. The fixtures have multiline quoted fields, HTML, entities, an auto review, a Spanish review, an empty review, PII and a company host. The test asserts the selection, the 3-per-listing cap, the parsed price/amenities/HTML, exact redacted strings, `redaction_count`, zero email and 10-digit-phone matches, that no raw names remain, and an idempotent rerun.

Not redacted: listing descriptions and names. They are the host's public listing copy, and the SPEC only requires redacting reviews.

## Phase 2: Embeddings backfill

Built:
- `EmbedCommand` (`embed [--batch-size=100] [--concurrency=4]`) and `EmbedService`.
  - **Load:** loads `id, comments_redacted` where `embedding IS NULL`, ordered by id.
  - **Embed:** batches of 100 run on `Executors.newVirtualThreadPerTaskExecutor()`, with a `Semaphore(4)` capping in-flight batches.
  - **Write:** each batch is written as soon as it returns, in one statement: `UPDATE reviews r SET embedding = v.emb FROM (VALUES (CAST(? AS bigint), CAST(? AS vector)), …) v(id, emb) WHERE r.id = v.id AND r.embedding IS NULL`. Vectors are bound as `'[..]'` strings.
  - **Errors:** a failed batch is logged with ids only and counted, and the command exits non-zero with "rerun `embed` to fill the remaining gaps". It is resumable by construction.
  - **Logs:** total tokens (from the API `usage`) and the cost at $0.02 / 1M tokens.
  - Only the redacted text is embedded.
- The existing `OpenAiEmbeddingClient`/`OpenAiHttp` were reviewed and left unchanged. They already do 100-input batches, a 20 s read timeout and exponential backoff on 429/5xx/I/O errors.
- **HNSW: shipped as `V2__vector_index.sql`** (`CREATE INDEX IF NOT EXISTS reviews_embedding_hnsw ON reviews USING hnsw (embedding vector_cosine_ops)`), not as a separate `index` command. Flyway `outOfOrder` plus the fact that HNSW maintains itself on UPDATE make this the simplest correct option: rows with NULL embeddings are just not indexed. At 18k rows, incremental maintenance costs seconds. It was applied locally as v2 (alongside another agent's V3).
- `EmbedServiceTest` (`@IntegrationTest`, `FakeEmbeddingClient`):
  - 250 seeded reviews (3 batches) all get embedded.
  - The stored vector equals the fake vector of the redacted text (cosine distance < 1e-5).
  - A 2nd run has 0 pending and embeds 0.
  - Nulling 5 rows and rerunning embeds exactly 5.
  - The HNSW index exists.

Real run against the local DB with `text-embedding-3-small`, using `mvn -f backend spring-boot:run -Dspring-boot.run.arguments="embed"`:
- **Run 1:** Docker Desktop crashed mid-run (host memory pressure; all containers exited 255) and the DB went away. It embedded 16,300 of 18,000 in 180 batches, with 17 batches failing on the DB connection. 765,487 tokens, $0.01531, 280.9 s wall, most of it waiting through the outage. Exit code non-zero, as designed.
- **Run 2 (resume):** 1,700 pending → 1,700 embedded in 17 batches, 0 failed. 80,632 tokens, $0.00161, **17.6 s wall**.
- **Run 3:** "embedded 0 of 0 reviews in 0 batches", 12 ms.
- **Total: 846,119 tokens ≈ $0.0169.** A few of run 1's failed batches may have been billed by OpenAI before their DB write failed; at most 1,700 reviews' worth, about 80k tokens or $0.002.
- Clean-run throughput, extrapolated from run 2: about 100 reviews/s, so all 18,000 would take about 3 min.
- `SELECT count(*) FROM reviews WHERE embedding IS NULL` → **0** (18,000 / 18,000 embedded). Indexes on `reviews`: pkey, `reviews_listing_idx`, `reviews_tsv_idx`, `reviews_embedding_hnsw`.

### Eval run 2026-12-28T22:34

Command: `mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval` (full report: `eval-report.md`)

- nDCG@10 hybrid 0.856 / fts 0.835 / vector 0.819 (lift +0.021, p = 0.2144); MRR hybrid 0.838 / fts 0.851 / vector 0.805; 60 queries, 1009 judgments
- Citation support 91.4% (96/105 claims)
- Abstention at t = 0.775: unanswerable 20/20 abstained, answerable 40/40 answered (balanced 100.0%)
- Live leak suite: 0 leaks / 171 citations over 40 cases; eval answers: 0 / 279

## Phase 3: Hybrid search API

- `POST /api/search` → `HybridSearchService` → `HybridSearchRepository`: review-level RRF in one SQL statement (fts CTE + vec CTE, `ROW_NUMBER()`, `UNION ALL`, `SUM(1/(60+rnk))`), rolled up in Java to listings (score = sum of the top-3 review RRF scores; those 3 are the evidence).
- **Decision: OR-of-lexemes FTS** (`V3__search_functions.sql`, `staylens_or_tsquery`). `websearch_to_tsquery` ANDs every word, so "quiet place with fast wifi for remote work" matched almost nothing, making the FTS baseline artificially weak.
- **Decision: `ts_rank`, not `ts_rank_cd`.** The OR query matches ~55% of reviews (9,912 of 18,000 for the demo query), and cover density cost 73 ms against 18 ms for `ts_rank` (`EXPLAIN ANALYZE` on the fts CTE).
- **Decision: force HNSW for global vector search** (`SET LOCAL enable_seqscan = off`). The 1536-dim vectors are TOASTed and the planner doesn't charge for detoasting, so it chose a 246 ms seq scan over a 38 ms HNSW scan even after `ANALYZE`. Also `SET LOCAL hnsw.ef_search = 100` (the default 40 would cap the CTE at 40 rows) and `hnsw.iterative_scan = relaxed_order`, so filtered queries still fill the CTE.
- Filters are applied inside both CTEs (materialised `allowed` listing set), so a filter never starves the candidate pool.
- Snippets: `ts_headline` with control-character sentinels → HTML-escape in Java → sentinels become `<mark>`, so `<mark>` is the only tag that can ever appear. Vector-only hits get the first 200 characters.
- Query embeddings are cached in Caffeine (1,000 entries, 1 h). There's a Micrometer timer `staylens.search.latency` with p50/p95/p99.
- Listing and review ids are serialised as **JSON strings**: Inside Airbnb ids reach ~1.7e18, beyond JavaScript's 2^53, so the frontend would have silently rounded them.
- Tests: `HybridSearchIntegrationTest` (9, Testcontainers): FTS exact phrase, vector paraphrase ("noisy street" → "traffic sounds at night", which FTS misses), hybrid = union with RRF = Σ 1/(60+rank) and sorted, filters, listing scope, roll-up with `<mark>` evidence, escaping, REST validation, ids as strings. `SnippetMarkupTest` (4).

Measurements:
- Example query, `curl -XPOST localhost:8080/api/search -d '{"query":"quiet place with fast wifi for remote work, walkable to restaurants","limit":10}'` → 10 listings, each with 3 evidence snippets. Cold 0.72 s (includes the OpenAI embedding call).
- **Warm p50 23.1 ms, p95 31.6 ms** over 30 sequential curl calls of that query (loop: `for i in $(seq 1 30); do curl -s -o /dev/null -w "%{time_total}\n" -XPOST localhost:8080/api/search -H 'content-type: application/json' -d "$Q"; done | sort -n`), measured while the judge CLI was also loading the DB. Before the HNSW fix it was ~290 ms. In-process warm latency from `eval`: p50 12 ms, p95 21 ms (120 calls).

## Phase 4: Ask the reviews (RAG with citations + abstention)

- `POST /api/listings/{id}/ask` → `AskService`: listing-scoped hybrid retrieval (the listing's reviews are `MATERIALIZED` and scanned exactly, never a post-filtered HNSW scan) → top 8 → pre-check (abstain without the LLM if best distance > t **and** no FTS hit) → numbered excerpts `[R1]…[R8]` (the model never sees review ids) → JSON-only chat (`response_format: json_object`) → strict Jackson parse (trailing tokens rejected, typed fields), one retry → `CitationValidator` → `ask_log`.
- The validator maps `R#` → review id, drops anything not among this request's excerpts or from another listing (raw ids, `R9`, `listing:…/review:…`), drops claims left with no citations, abstains if nothing survives, records identifiable dropped ids in `ask_log.dropped_ids`, and strips inline `[R1]` labels from the answer text.
- The question is sanitised (control chars, NUL, which Postgres rejects, and fake `</question>` delimiters) and treated as untrusted in the system prompt.
- `POST /api/compare` → `CompareService`: one ask per listing on virtual threads, each strictly scoped.
- Tests: `CitationValidatorTest` (15 unit), `AskIntegrationTest` (12, scripted fake chat: hallucinated R9 dropped, uncited claim dropped, malformed JSON → 1 retry → abstain, retry success, pre-check skips the LLM, chat failure → abstain, 404/400, compare scoping), `LeakRegressionTest` (43: 40 `@ParameterizedTest` cases from `data/eval/leak_cases.json` with an adversarial fake model that cites other listings on every case, plus abstention and prompt-content checks), and `LiveLeakRegressionTest` (`@Tag("live")`, real model and real data).
- Manual demo on listing 942934: "Is it noisy at night?" → cited answer, 3–4 claims each with citations. "Is there a hot tub?" → `abstained: true` (`model_abstained`).

## Phase 6: Evaluation

- Commands: `mvn -f backend spring-boot:run -Dspring-boot.run.arguments=questions`, then `=judge`, then `=eval` → `eval-report.md`.
- `questions`: 40 answerable (listing has ≥3 reviews matching the topic regex) + 20 unanswerable (0 matches, broad regex) over 60 distinct listings, seeded.
- `judge`: pooled top-10 from fts/vector/hybrid per query → 1,009 pairs graded 0/1/2 by gpt-5.4-mini (0: 108, 1: 239, 2: 662). A second judge (gpt-5.5) on a seeded 20% sample (202 pairs) gave exact agreement 78.7%, binary 93.1%, κ = 0.608. Run three times (resumable) so the pool matches the final ranking code (ts_rank, HNSW).
- **Hand checks:** the 202-pair relevance sample is in `data/eval/qrels_handcheck.md` and the 20-claim citation sample in `data/eval/citation_handcheck.md`, both with a blank *Human* column. Claude Code (an AI) reviewed the 20 claims and agreed with the judge 20/20 (18 supported, 2 partial). **A human hand check is still pending.**
- Results (full table in `eval-report.md`): nDCG@10 hybrid 0.856 / fts 0.835 / vector 0.819; lift +0.021, p = 0.21 (not significant), per-query 24 wins / 17 ties / 19 losses. Citation support 91.4% (96/105; 9 partial, 0 unsupported). Abstention 20/20 and 40/40 at t = 0.775 (the plateau 0.65–0.775 is all 100%; at 0.55, 98.8%). Leaks 0/171 live, 0/279 across eval answers.
- **Threshold:** `staylens.ask.abstain-distance` set to 0.775 from the sweep (pre-registered rule: best balanced accuracy, ties to the higher threshold). It was tuned and measured on the same 60 questions, so it's optimistic.
- **Interpretation:** the hybrid gain is real but small here. With a generous judge, two-thirds of pooled pairs are "highly relevant" (broad queries like "free parking" match many listings), so nDCG saturates near 0.83 for every mode. Hybrid helps most on paraphrastic queries and loses on some keyword-exact ones. I didn't tune RRF parameters on these queries, since that would overfit the test set.

## Phase 7: Load test, CI, README

- **Gatling** (`loadtest/`, Java DSL): 20 concurrent users, 10 s ramp then 120 s steady, `POST /api/search` rotating through the 60 eval queries, hybrid mode, limit 10. The backend ran locally (`mvn -f backend spring-boot:run`) against Docker Postgres on an Apple-silicon Mac, with the real OpenAI embeddings.
  - **Cold** (backend restarted first, empty embedding cache): `mvn -f loadtest gatling:test -Dusers=20 -Dduration=120 -DbaseUrl=http://localhost:8080` → 35,951 requests, 0 KO, **p50 62 ms, p95 130 ms, p99 183 ms**, max 750 ms, 274 rps.
  - **Warm** (same command, same process): 36,339 requests, 0 KO, **p50 63 ms, p95 126 ms, p99 163 ms**, max 314 ms, 277 rps.
  - Cold and warm are close because only the first pass over the 60 distinct queries pays for OpenAI embeddings (visible in the cold max). After that the cache is warm, and the load is pure Postgres (FTS + HNSW).
- **CI** (`.github/workflows/ci.yml`): green on GitHub for pushes `2051f99` onward (backend `mvn verify` with Testcontainers, frontend `npm ci && npm run build && npm test`, load-test compile).
- **README:** screenshots from a live headless-Chrome click-through (`docs/screenshots/`), Mermaid architecture, 5-command run, eval table, design decisions, attribution, limitations. `DEMO.md` has the 6 demo flows.
- Live end-to-end click-through (puppeteer-core against `npm run dev` + backend): search → 12 cards with 96 `<mark>` highlights → listing → "Is it noisy at night?" → 4 citation chips, chip click focuses the cited review → "Is there a hot tub?" → exact abstention text → compare 2 listings on parking → per-column chips and inline snippet. 0 console errors.

### Eval run 2026-12-29T13:05

Command: `mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval` (full report: `eval-report.md`)

- nDCG@10 hybrid 0.852 / fts 0.826 / vector 0.830 (lift +0.026, p = 0.1745); MRR hybrid 0.842 / fts 0.900 / vector 0.827; 60 queries, 1538 judgments
- Citation support 92.5% (99/107 claims)
- Abstention at t = 0.775: unanswerable 20/20 abstained, answerable 40/40 answered (balanced 100.0%)
- Live leak suite: 0 leaks / 173 citations over 40 cases; eval answers: 0 / 322

### Eval run 2026-12-29T13:15

Command: `mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval` (full report: `eval-report.md`)

- nDCG@10 hybrid 0.847 / fts 0.826 / vector 0.829 (lift +0.021, p = 0.2504); MRR hybrid 0.833 / fts 0.900 / vector 0.827; 60 queries, 1542 judgments
- Citation support 95.0% (95/100 claims)
- Abstention at t = 0.775: unanswerable 20/20 abstained, answerable 39/40 answered (balanced 98.8%)
- Live leak suite: 0 leaks / 168 citations over 40 cases; eval answers: 0 / 293

### Ranking tuning 2026-12-29

- Added weighted RRF (`Fusion(k, wFts, wVec)`), configurable candidate depth and listing roll-up (`SearchTuning`), and the `tune` CLI: 30/30 dev/test split (seed 2026), ~250 configurations scored on dev, 531 newly surfaced (query, listing) pairs judged with the same judge and rubric, report on test only (`data/eval/tuning.md`).
- First pick (best dev score) was hybrid depth 600: test 0.851, but Gatling p95 299 ms / 112 req/s. Selection changed to the smallest depth within 0.002 dev nDCG of the best (a dev-only, latency-aware rule) and rerun: hybrid depth 300, k 60, top 3.
- Held-out test nDCG@10, original → tuned: hybrid 0.837 → 0.843, FTS 0.815 → 0.827, vector 0.799 → 0.831. Hybrid vs FTS +0.015, p = 0.61: tuning helped the baselines most and did not make hybrid significantly better.
- Gatling (20 users, 120 s) with tuned settings: 23,174 requests, 0 KO, p50 99 / p95 186 / p99 272 ms, 177 req/s.

### Hard-query benchmark 2026-12-30

- `data/eval/queries_hard.json`: 40 queries (14 paraphrase, 13 exact place names each mentioned in ≥3 listings' reviews, 13 mixed), written and fixed before any search ran on them. New `hard` CLI pools top-10 of all modes at production settings, judges with the same judge (699 pairs; second judge on 20%: 72.9% exact, 80.7% binary, κ = 0.579), writes `data/eval/hard-report.md`.
- nDCG@10: hybrid 0.737, FTS 0.752, vector 0.711. Paraphrase: hybrid best (0.785). Exact: hybrid 0.641 vs FTS 0.759 (p = 0.09). Equal-weight RRF lets vector noise crowd out rare-term keyword hits (e.g. "Folk Art Center": hybrid 0.000, FTS 0.467). Not tuned on; reported as is.
