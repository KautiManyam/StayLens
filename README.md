# StayLens

**Search and compare short-term rentals by asking plain-English questions over guest reviews, with AI answers that cite the exact reviews they come from, and that say "the reviews don't say" instead of guessing.**

Java 21 · Spring Boot 3.5 · PostgreSQL 16 + pgvector · React 18 + TypeScript · OpenAI embeddings + chat · Testcontainers · Gatling

![Search results with highlighted review evidence](docs/screenshots/search.png)

| Ask the reviews, with citations | Compare listings on one question |
|---|---|
| ![Cited answer](docs/screenshots/listing-ask.png) | ![Compare](docs/screenshots/compare.png) |

## What it does

- **Hybrid search** over 300 Asheville, NC listings and 18,000 redacted guest reviews. Keyword full-text search and semantic vector search are fused with **reciprocal rank fusion in one SQL statement**, then rolled up from reviews to listings. Results show the review snippets that matched, highlighted.
- **Ask the reviews** on any listing ("Is the street noisy at night?"). You get a short answer where **every claim cites the reviews it came from**. Click a citation chip to jump to that review.
- **Abstains** when the reviews don't cover the question ("Is there a hot tub?" on a listing no guest ever mentioned one for).
- **Compare 2–3 listings** side by side on the same question. Each column is answered independently, strictly from its own listing's reviews.
- **Privacy by construction:** reviews are redacted of names, emails, phone numbers, URLs and addresses *before* they are stored, so personal information never reaches the database, the logs or the AI provider.
- **No cross-listing leaks:** an answer can only ever cite the asked listing's reviews. This is enforced in SQL and again in a Java validator, and checked by a 40-case adversarial regression suite.

## Results

Measured by the evaluation harness (`eval-report.md`, which has the full tables and exact commands):

| Metric | Result | Dataset |
|---|---|---|
| nDCG@10 on 30 held-out queries: hybrid / keyword (FTS) / vector | **0.843** / 0.827 / 0.831, each mode with its own tuned settings | 30 test queries never used for tuning (`data/eval/tuning.md`) |
| Hybrid lift over FTS, held-out | +0.015 nDCG@10, wins 14 / ties 5 / losses 11; not significant (p = 0.61) | same |
| nDCG@10 on all 60 queries | 0.847 / 0.826 / 0.829 (lift +0.021, p = 0.25) | 60 queries, 1,542 graded (query, listing) pairs |
| Hard-query benchmark (40 queries written to separate the modes) | hybrid 0.737 / FTS 0.752 / vector 0.711. Hybrid best on paraphrases (0.785 vs 0.746), well behind FTS on exact place names (0.641 vs 0.759) | `data/eval/hard-report.md`, 699 graded pairs |
| Citation support | **95.0%** of claims fully supported, 5% partial, **0% unsupported** | 100 claims, 40 answerable questions |
| Abstention accuracy | **20/20** unanswerable abstained, **39/40** answerable answered | 60 questions |
| Cross-listing leaks | **0** of 168 citations (live adversarial suite), 0 of 293 (all eval answers) | 40 leak cases |
| Search latency (warm) | **p50 28 ms**, p95 64 ms in-process | 60 queries |
| Load test, 20 concurrent users | **p95 186 ms** (p50 99, p99 272), 177 req/s, 0 errors over 23K requests | Gatling, 2 min steady state |

Relevance labels are LLM judgments (gpt-5.4-mini, fixed rubric, pooled from all three modes). A second model (gpt-5.5) agreed exactly on 78.7% and on relevant/not-relevant on 93.1% of a 20% sample (κ = 0.61). Two-thirds of pooled pairs were graded highly relevant, a ceiling that compresses differences between modes. Search settings were tuned per mode on 30 dev queries and reported on the other 30 (`data/eval/tuning.md`): tuning raised every mode a little, mostly the single-method baselines, and did not open a significant gap. See `eval-report.md` §1 and the limitations below.

## Architecture

```mermaid
flowchart LR
    subgraph Browser
        UI[React + TS<br/>Search / Listing / Compare]
    end
    subgraph Backend["Spring Boot 3.5 (Java 21)"]
        SC[SearchController] --> HS[HybridSearchService]
        AC[AskController] --> AS[AskService]
        AC --> CS[CompareService<br/>virtual threads]
        CS --> AS
        HS --> QE[QueryEmbedder<br/>Caffeine cache]
        AS --> QE
        HS --> HR[HybridSearchRepository<br/>RRF SQL]
        AS --> HR
        AS --> CV[CitationValidator]
        AS --> LLM[ChatClient]
        QE --> EMB[EmbeddingClient]
    end
    subgraph Postgres["PostgreSQL 16 + pgvector"]
        L[(listings)]
        R[(reviews<br/>tsvector GIN + HNSW)]
        LOG[(ask_log)]
    end
    subgraph OpenAI
        E[text-embedding-3-small]
        C[gpt-5.4-mini<br/>JSON mode]
    end
    UI -- /api --> SC & AC
    HR --> R & L
    AS --> LOG
    EMB --> E
    LLM --> C
    subgraph Offline["CLI (same jar)"]
        ING[ingest + Redactor] --> L & R
        EM[embed backfill] --> R
        EV[eval / judge] --> HS & AS
    end
```

**Ask pipeline:** listing-scoped hybrid retrieval (top 8) → abstain early if nothing is close *and* no keyword matched → numbered excerpts `[R1]…[R8]` → model returns JSON only → strict parse, with one retry → `CitationValidator` maps `R#` to review ids, drops any citation outside this request's excerpts or this listing, and drops claims left without citations → nothing left means abstain → `ask_log`.

## Run it (5 commands)

Prerequisites: JDK 21, Maven 3.9+, Node 20+, Docker running, an OpenAI API key. Download `listings.csv.gz` and `reviews.csv.gz` for Asheville from [Inside Airbnb](https://insideairbnb.com/get-the-data/) into `data/raw/`.

```bash
export OPENAI_API_KEY=sk-...                  # or put OPENAI_API_KEY=... in a .env file at the repo root
docker compose up -d --wait                   # Postgres 16 + pgvector
mvn -f backend spring-boot:run -Dspring-boot.run.arguments="ingest --listings=data/raw/listings.csv.gz --reviews=data/raw/reviews.csv.gz --max-listings=300"
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=embed    # ~1M tokens, about $0.02
mvn -f backend spring-boot:run & npm --prefix frontend install && npm --prefix frontend run dev
```

Open http://localhost:5173. The API is on http://localhost:8080 (`/api/health`, `/api/search`, `/api/listings/{id}`, `/api/listings/{id}/ask`, `/api/compare`, `/api/filters`).

No key? The backend still boots with a deterministic fake embedder, and `/ask` abstains. The frontend also has a mock mode (`npm --prefix frontend run dev:mock`).

### Tests, evaluation, load test

```bash
mvn -f backend verify                          # unit + Testcontainers integration tests (no API key needed)
npm --prefix frontend test                     # sanitizer tests (vitest)
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=questions   # build data/eval/ask_questions.json
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=judge       # build data/eval/qrels.json (LLM judges)
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval        # writes eval-report.md
mvn -f loadtest gatling:test -Dusers=20 -Dduration=120                 # needs the backend running
# live leak suite against the real model:
mvn -f backend test -Dgroups=live -DexcludedGroups= -Dtest=LiveLeakRegressionTest -Dsurefire.failIfNoSpecifiedTests=false
```

## Design decisions

- **Why hybrid search.** Keyword search nails exact terms like "hot tub" but misses paraphrases. Vector search catches meaning ("traffic sounds" vs. "noisy") but can drift. RRF merges the two **by rank, not score**, so the two scoring scales never have to be calibrated against each other.
- **Why RRF in SQL with window functions.** One round trip: `ROW_NUMBER()` turns each ranking into ranks, the two are combined with `UNION ALL`, and `SUM(1/(60 + rank))` fuses them (k = 60 is the standard constant). Listing filters are applied *inside* both CTEs, so a filter never starves the candidate pool. HNSW uses pgvector's iterative scan so filtered vector queries still return enough rows (`SET LOCAL hnsw.iterative_scan = relaxed_order`; `ef_search` raised above the CTE limit).
- **A fair FTS baseline.** `websearch_to_tsquery` ANDs every word, so a long natural-language query matches almost nothing. StayLens ORs the query's lexemes instead (`staylens_or_tsquery`), and `ts_rank` still rewards reviews matching more of them (`ts_rank_cd` was 4x slower for no quality gain). The hybrid lift is measured against this stronger baseline.
- **Why the listing scope is enforced in SQL and Java, not the prompt.** A model can be talked into things. Retrieval only ever sees one listing's reviews (materialised and scanned exactly), the model only sees opaque labels (`R1`…`R8`, never ids), and the validator drops any citation outside that set. That's defense in depth, and the leak suite proves it with an adversarial fake model that tries to cite other listings on every case.
- **Why abstain.** A wrong confident answer costs more trust than "the reviews don't say." The early-abstention threshold was tuned on labeled data (`eval-report.md`, §3), not guessed.
- **Why redact before storage.** Personal information never reaches the database, the logs or the AI provider. The redactor is pure Java (regexes plus a bundled first-name list with common-word exceptions like "Grace period" and "May was lovely"), and raw text is never written anywhere.
- **Why Java.** Strong typing for the API contracts (records mirrored in `frontend/src/api.ts`), mature testing with Testcontainers against a real Postgres, and virtual threads for parallel compare calls and backfills without callback code.
- **Why Testcontainers.** The search SQL *is* the core logic. Mocking the database would test nothing, so the tests run against `pgvector/pgvector:pg16`.
- **Tuning without overfitting.** Candidate depth, RRF k and weights, and how reviews roll up to a listing are tuned per mode by `tune`: the 60 queries are split 30/30 with a fixed seed, about 250 configurations are scored on dev only (newly surfaced listings are judged first, so no configuration is penalised for finding something new), and each mode takes the smallest candidate depth within 0.002 nDCG of its best dev score, since depth is what costs latency. Only the held-out 30 are reported. Keyword and vector get the same search as hybrid, so the comparison stays fair.
- **Honest evaluation.** Relevance judgments are pooled from all three modes and graded by an LLM with a fixed rubric. A different, stronger model re-grades a 20% sample to measure agreement, and citation support is judged by a different model than the one that wrote the answers. Hand-check sheets are in `data/eval/*_handcheck.md`.

## Repository layout

```
backend/   Spring Boot app + CLI (ingest, embed, questions, judge, tune, hard, eval)
frontend/  Vite + React + TS
loadtest/  Gatling (Java DSL)
data/eval/ queries, judgments, ask questions, leak cases, hand-check sheets
SPEC.md    build spec · BUILD_LOG.md decisions and measurements · eval-report.md metrics
```

## Limitations

- One city (Asheville), 300 listings, at most 60 most recent reviews each. Scores reflect this corpus.
- Relevance judgments and citation-support verdicts come from LLM judges. They're checked against a second model, but the hand checks in `data/eval/*_handcheck.md` are the real ground truth.
- The abstention threshold was tuned and measured on the same 60 questions, so that number is optimistic. (Search settings, by contrast, are reported on held-out queries.)
- On this benchmark hybrid search is not significantly better than keyword or vector search alone. Most queries are broad enough that many listings satisfy them, so all three modes score 0.83–0.85. On a harder 40-query set (`data/eval/hard-report.md`) hybrid wins on paraphrases but loses to keyword search on exact place names, because equal-weight RRF lets unrelated vector results crowd out the few precise keyword hits. Adaptive fusion weights are the obvious next step.
- Redaction is rule-based: it catches the common patterns (and the tests cover false positives), but it can't promise to catch every personal detail in free text.
- Answers summarise what guests said, which can be outdated or wrong. Every claim links to its source for that reason.
- Without an `OPENAI_API_KEY`, semantic search falls back to a non-semantic hash embedder, and asking always abstains.

## Data & attribution

Listing and review data from [Inside Airbnb](https://insideairbnb.com/), Asheville, North Carolina (scraped 2026-09-19), licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The raw files are not redistributed in this repo (`data/raw/` is gitignored). StayLens is not affiliated with Airbnb or Inside Airbnb.
