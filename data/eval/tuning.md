# StayLens ranking tuning

Generated 2026-12-29T13:12 in 184 s with:

```
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=tune
```

**Protocol.** The 60 queries were split once (seed 2026) into 30 *dev* and 30 *test* queries. Every configuration below was scored on dev only; each mode's configuration was picked on dev as the smallest candidate depth within 0.002 nDCG of the best dev score (depth drives latency), then measured once on test, which played no part in choosing it. FTS and vector get the same search over depth, k and roll-up as hybrid, so the comparison stays fair. Listings a configuration surfaced that had no judgment yet were graded by the same judge and rubric as `judge` (1538 judgments before, 1542 after); unjudged still counts as 0.

Dev: q01, q05, q07, q08, q09, q10, q11, q14, q17, q18, q20, q21, q23, q24, q26, q27, q29, q33, q34, q35, q36, q38, q41, q43, q48, q49, q51, q52, q53, q57
Test: q02, q03, q04, q06, q12, q13, q15, q16, q19, q22, q25, q28, q30, q31, q32, q37, q39, q40, q42, q44, q45, q46, q47, q50, q54, q55, q56, q58, q59, q60

## Held-out test results (30 queries)

| Mode | Original config | Tuned config | nDCG@10 original | nDCG@10 tuned | Warm latency (tuned) |
|---|---|---|---|---|---|
| hybrid | `depth=100 k=60 wF=1 wV=1 top3 decay=1` | `depth=300 k=60 wF=1 wV=1 top3 decay=1` | 0.837 | **0.843** | 17.9 ms |
| fts | `depth=100 k=60 wF=1 wV=1 top3 decay=1` | `depth=300 k=10 wF=1 wV=1 top5 decay=1` | 0.815 | **0.827** | 25.0 ms |
| vector | `depth=100 k=60 wF=1 wV=1 top3 decay=1` | `depth=300 k=10 wF=1 wV=1 top10 decay=1` | 0.799 | **0.831** | 13.8 ms |

| Comparison on test (tuned configs) | Δ nDCG@10 | paired randomization p | wins / ties / losses |
|---|---|---|---|
| hybrid vs FTS | +0.015 | 0.6094 | 14 / 5 / 11 |
| hybrid vs vector | +0.011 | 0.6339 | 10 / 11 / 9 |
| hybrid tuned vs hybrid original | +0.005 | 0.5619 | 11 / 11 / 8 |

## Dev results (30 queries, used for choosing)

| Mode | nDCG@10 original | nDCG@10 tuned |
|---|---|---|
| hybrid | 0.839 | 0.851 |
| fts | 0.820 | 0.825 |
| vector | 0.804 | 0.830 |

Dev scores are optimistic by construction (the best of many tries); only the test table is a fair estimate.

### Top 10 of 168 hybrid configurations on dev

| Config | dev nDCG@10 |
|---|---|
| `depth=600 k=60 wF=1 wV=1 top3 decay=1` | 0.852 |
| `depth=600 k=10 wF=1 wV=0.5 top10 decay=1` | 0.852 |
| `depth=300 k=60 wF=1 wV=1 top3 decay=1` | 0.851 |
| `depth=300 k=10 wF=1 wV=0.5 top10 decay=1` | 0.851 |
| `depth=600 k=10 wF=1 wV=0.5 top5 decay=1` | 0.849 |
| `depth=600 k=10 wF=1 wV=1 top10 decay=1` | 0.848 |
| `depth=600 k=10 wF=1 wV=1 top5 decay=1` | 0.847 |
| `depth=600 k=60 wF=1 wV=0.5 top3 decay=1` | 0.846 |
| `depth=300 k=10 wF=1 wV=0.5 top5 decay=1` | 0.846 |
| `depth=600 k=60 wF=1 wV=0.5 top10 decay=0.5` | 0.844 |

### Top 10 of 42 fts configurations on dev

| Config | dev nDCG@10 |
|---|---|
| `depth=300 k=10 wF=1 wV=1 top5 decay=1` | 0.825 |
| `depth=300 k=10 wF=1 wV=1 top10 decay=1` | 0.824 |
| `depth=600 k=10 wF=1 wV=1 top10 decay=1` | 0.823 |
| `depth=600 k=10 wF=1 wV=1 top5 decay=1` | 0.821 |
| `depth=100 k=60 wF=1 wV=1 top5 decay=0.5` | 0.820 |
| `depth=100 k=60 wF=1 wV=1 top10 decay=0.5` | 0.820 |
| `depth=100 k=60 wF=1 wV=1 top3 decay=1` | 0.820 |
| `depth=100 k=60 wF=1 wV=1 top5 decay=1` | 0.820 |
| `depth=100 k=60 wF=1 wV=1 top10 decay=1` | 0.819 |
| `depth=100 k=10 wF=1 wV=1 top3 decay=1` | 0.819 |

### Top 10 of 42 vector configurations on dev

| Config | dev nDCG@10 |
|---|---|
| `depth=300 k=10 wF=1 wV=1 top10 decay=1` | 0.830 |
| `depth=600 k=10 wF=1 wV=1 top10 decay=1` | 0.827 |
| `depth=600 k=60 wF=1 wV=1 top10 decay=0.5` | 0.826 |
| `depth=600 k=60 wF=1 wV=1 top5 decay=0.5` | 0.826 |
| `depth=600 k=60 wF=1 wV=1 top3 decay=0.5` | 0.825 |
| `depth=300 k=60 wF=1 wV=1 top10 decay=0.5` | 0.825 |
| `depth=300 k=60 wF=1 wV=1 top5 decay=0.5` | 0.825 |
| `depth=100 k=60 wF=1 wV=1 top3 decay=0.5` | 0.824 |
| `depth=300 k=10 wF=1 wV=1 top5 decay=1` | 0.824 |
| `depth=600 k=60 wF=1 wV=1 top3 decay=1` | 0.823 |

Knobs: *depth* = candidate reviews each ranking contributes before fusion; *k* = RRF constant; *wF / wV* = weights on the FTS and vector ranks; *topN decay d* = a listing scores Σ d^i · rrf_i over its N best reviews (d = 1 is a plain sum).
