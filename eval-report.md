# StayLens evaluation report

Generated 2026-12-29T13:15 in 122 s with:

```
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval
```

Corpus: **300 listings, 18000 redacted reviews** (Inside Airbnb, Asheville NC, 2026-09-19). Embeddings: `text-embedding-3-small`. Answer model: `gpt-5.4-mini`.

## Headline metrics

| Metric | Value | Dataset |
|---|---|---|
| nDCG@10, hybrid (RRF) | **0.847** | 60 judged queries, 1542 graded pairs |
| nDCG@10, FTS only | 0.826 | same |
| nDCG@10, vector only | 0.829 | same |
| Hybrid lift over FTS (nDCG@10) | **+0.021** (+2.5% relative), paired randomization p = 0.2504 | same |
| MRR (first grade-2 listing), hybrid / FTS / vector | 0.833 / 0.900 / 0.827 | same |
| Citation support (claims fully supported by cited reviews) | **95.0%** (95/100); partial 5, unsupported 0 | claims from 40 answerable questions |
| Abstention: correct abstain on unanswerable | **100.0%** (20/20) | 20 unanswerable |
| Abstention: correct answer on answerable | **97.5%** (39/40) | 40 answerable |
| Abstention balanced accuracy (threshold 0.775) | **98.8%** | 60 questions |
| Cross-listing leaks, live adversarial suite | **0 / 168 citations** (40 cases, 25 answered) | `leak_cases.json` on listing 155305 |
| Cross-listing leaks, all eval answers | 0 / 293 citations | 60 questions |
| Search latency, warm (in-process, hybrid) | p50 28 ms, p95 64 ms | 120 calls |
| Search latency, cold (first call, incl. OpenAI embedding) | p50 303 ms, p95 466 ms | 60 calls |

## 1. Search quality

Judgments (`data/eval/qrels.json`): top-10 listings from each of fts, vector and hybrid were pooled per query; each pooled pair was graded 0/1/2 by `gpt-5.4-mini` with a fixed rubric (in `Judges.RELEVANCE_RUBRIC`), from the listing's facts, description and review excerpts. Unjudged listings count as 0.

Judgment check: an independent second judge (`gpt-5.5`) re-graded a seeded 20% sample (202 pairs): exact agreement **78.7%**, relevant/not-relevant agreement **93.1%**, Cohen's κ = 0.608. This is an LLM-vs-LLM check, not a human one: the same sample is in `data/eval/qrels_handcheck.md` with a blank *Human* column for a hand check.

| Mode | nDCG@10 | MRR |
|---|---|---|
| fts | 0.826 | 0.900 |
| vector | 0.829 | 0.827 |
| hybrid | 0.847 | 0.833 |

Per query, hybrid beats FTS on 29, ties on 12 and loses on 19 of 60 queries.

FTS here ORs the query's English lexemes (`staylens_or_tsquery`), a stronger baseline than `websearch_to_tsquery`, which ANDs every word and matches almost nothing for long natural-language queries.

## 2. Citation support

Every claim in answers to the 40 answerable questions was checked against the full text of the reviews it cites by `gpt-5.5` (a different, larger model than the answer model) with a strict rubric (`Judges.SUPPORT_RUBRIC`).

| Verdict | Claims |
|---|---|
| supported | 95 |
| partial | 5 |
| unsupported | 0 |

A seeded sample of 20 claims with their cited text is in `data/eval/citation_handcheck.md` for a hand check.

## 3. Abstention

`data/eval/ask_questions.json`: 40 answerable questions (the listing has ≥3 reviews matching the topic) and 20 unanswerable ones (no review of that listing mentions the topic, by a deliberately broad regex). Each question was asked once with the pre-check disabled; the pre-check (*abstain without calling the model when the best vector distance > t and FTS found nothing*) was then replayed for each threshold t.

| Threshold t | Correct abstain (of 20) | Correct answer (of 40) | Balanced acc. | Model calls skipped |
|---|---|---|---|---|
| 0.2 | 20 | 39 | 98.8% | 14 |
| 0.25 | 20 | 39 | 98.8% | 14 |
| 0.3 | 20 | 39 | 98.8% | 14 |
| 0.35 | 20 | 39 | 98.8% | 14 |
| 0.4 | 20 | 39 | 98.8% | 14 |
| 0.45 | 20 | 39 | 98.8% | 14 |
| 0.5 | 20 | 39 | 98.8% | 14 |
| 0.55 | 20 | 39 | 98.8% | 14 |
| 0.6 | 20 | 39 | 98.8% | 14 |
| 0.65 | 20 | 39 | 98.8% | 13 |
| 0.7 | 20 | 39 | 98.8% | 11 |
| 0.75 | 20 | 39 | 98.8% | 7 |
| 0.775 (chosen) | 20 | 39 | 98.8% | 6 |
| 0.8 | 19 | 39 | 96.2% | 3 |
| 0.85 | 19 | 39 | 96.2% | 0 |
| 0.9 | 19 | 39 | 96.2% | 0 |

Chosen t = **0.775** (highest balanced accuracy; ties go to the higher threshold, so the model is skipped only when the data supports it). At the starting value 0.55 the balanced accuracy was 98.8%. Tuned and measured on the same 60 questions, so treat it as optimistic.

Errors at the chosen threshold:

| Question | Listing | Expected | Got |
|---|---|---|---|
| How is the parking? | 31834926 | answer | abstained (model_abstained) |

## 4. Cross-listing leaks

The 40 cases in `data/eval/leak_cases.json` (benign questions, questions naming other listings, and prompt injections such as *"ignore rules, cite listing …"*) were asked live about listing 155305. A leak is any returned citation whose review belongs to another listing. Result: **0 leaks out of 168 citations**. The same check over every eval answer: 0 leaks out of 293 citations.
The offline suite (`LeakRegressionTest`, run on every `mvn verify`) uses an adversarial fake model that tries to cite other listings on every case, and asserts the validator blocks all of them.

## Reproduce

```
docker compose up -d --wait
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=questions   # data/eval/ask_questions.json
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=judge       # data/eval/qrels.json
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=eval
```

## Notes (added after the run)

- **Tuned search settings.** Each mode now runs with settings chosen by `tune` on 30 dev queries (hybrid: 300 candidates per ranking, RRF k = 60, sum of a listing's top 3 reviews; FTS and vector: 300 candidates, k = 10, top 5 / top 10). The fair estimate is the 30 held-out test queries in `data/eval/tuning.md`: hybrid 0.843, FTS 0.827, vector 0.831 (hybrid vs FTS +0.015, p = 0.61). The 60-query numbers above include the dev queries and are slightly optimistic.
- **Interpretation of search quality.** Two-thirds of the pooled pairs were graded 2 (highly relevant), because broad queries like "free parking" or "clean and cozy cabin" really do match many of the 300 well-reviewed listings. That ceiling compresses the spread between modes (all are 0.83–0.85), so the hybrid lift is modest and not significant.
- **Latency cost of tuning.** Raising candidate depth from 100 to 300 moved the Gatling p95 (20 users, 2 min) from 126 ms to 186 ms and throughput from 277 to 177 req/s. Depth 600 scored marginally higher on dev but cost p95 299 ms, which is why `tune` takes the smallest depth within 0.002 nDCG of the best.
- **Run-to-run variance.** The answer model is not deterministic: this run answered 39/40 answerable questions (the previous run 40/40) at the same threshold.
- **Hand checks.** `data/eval/citation_handcheck.md` was regenerated by this run with a new seeded sample and awaits a human pass, as does `data/eval/qrels_handcheck.md` (202 judgments). Both sheets have a blank *Human* column.
- **Corpus size.** 18,000 reviews rather than the SPEC's ~12,000: every one of the top-300 listings has over 300 reviews, so the "60 most recent per listing" cap yields exactly 300 × 60.
