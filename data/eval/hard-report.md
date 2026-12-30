# StayLens hard-query benchmark

Generated 2026-12-30T12:37 in 134 s with:

```
mvn -f backend spring-boot:run -Dspring-boot.run.arguments=hard
```

**What this is.** 40 queries (`data/eval/queries_hard.json`) written to separate the modes, because the main 60 are broad enough that every mode scores near the ceiling. *Paraphrase* (14) queries share few words with the reviews that answer them; *exact* (13) name specific places (each mentioned in reviews of at least 3 listings); *mixed* (13) need both. The queries were written and fixed before any search ran on them, and nothing was tuned on them: every mode uses the settings `tune` chose on the main set. They were written by the developer knowing what hybrid search is meant to be good at, so read this as a stress test, not a random sample of real traffic.

**Judgments.** Top-10 of all three modes pooled, graded 0/1/2 by the same judge and rubric as the main set: 699 pairs (0: 145, 1: 254, 2: 300). A second judge re-graded a seeded 20% sample (140 pairs): exact agreement 72.9%, relevant/not-relevant 80.7%, Cohen's κ = 0.579.

## Results

| Queries | n | hybrid | FTS | vector | hybrid − FTS (p) | hybrid − vector (p) |
|---|---|---|---|---|---|---|
| all | 40 | 0.737 | 0.752 | 0.711 | -0.016 (0.6127) | +0.025 (0.1609) |
| paraphrase | 14 | 0.785 | 0.746 | 0.766 | +0.039 (0.1955) | +0.019 (0.3893) |
| exact | 13 | 0.641 | 0.759 | 0.558 | -0.118 (0.0882) | +0.084 (0.0456) |
| mixed | 13 | 0.780 | 0.752 | 0.806 | +0.028 (0.6042) | -0.026 (0.4174) |

nDCG@10; p = two-sided paired randomization test, 20,000 permutations.

MRR (first grade-2 listing): hybrid 0.781, FTS 0.781, vector 0.748.

Per query, hybrid vs FTS: 24 / 2 / 14 (wins / ties / losses); hybrid vs vector: 21 / 6 / 13.

## Findings (added after the run)

- **Overall, hybrid did not beat keyword search on this set** (0.737 vs 0.752, p = 0.61). It did beat vector search (+0.025) and won more queries against FTS than it lost (24 / 2 / 14), but its losses were larger.
- **Paraphrase queries: hybrid best** (0.785 vs FTS 0.746 and vector 0.766), the case fusion is meant for.
- **Exact place names: hybrid well behind FTS** (0.641 vs 0.759, p = 0.09). When the embedding has no idea what a proper name means (Folk Art Center, UNC Asheville, Wicked Weed: vector nDCG 0.00–0.28), equal-weight RRF still mixes 300 unrelated vector candidates in with the few precise keyword hits and pushes those hits out of the top 10.
- **Likely fixes, not yet tried:** weight FTS up when its top hits match the whole query phrase, or skip fusion when vector and keyword results barely overlap. Either would have to be tuned on queries other than these 40, which would then need a fresh held-out set.

## Per query

| id | category | query | hybrid | FTS | vector |
|---|---|---|---|---|---|
| h01 | paraphrase | somewhere my elderly parents won't have to climb stairs | 0.492 | 0.698 | 0.423 |
| h02 | paraphrase | a place to recharge far from city noise | 0.855 | 0.741 | 0.897 |
| h03 | paraphrase | room for the kids to run around outside | 0.855 | 0.834 | 0.862 |
| h04 | paraphrase | romantic getaway for our anniversary | 0.958 | 0.948 | 0.958 |
| h05 | paraphrase | base for scenic drives to see the fall colors | 0.820 | 0.600 | 0.699 |
| h06 | paraphrase | reliable connection for video calls all week | 0.734 | 0.702 | 0.639 |
| h07 | paraphrase | kitchen good enough to cook big family dinners | 0.632 | 0.577 | 0.801 |
| h08 | paraphrase | feels secluded but still a short drive to town | 1.000 | 1.000 | 1.000 |
| h09 | paraphrase | host goes above and beyond with thoughtful touches | 1.000 | 1.000 | 1.000 |
| h10 | paraphrase | we could not sleep because of the neighbors | 0.730 | 0.615 | 0.699 |
| h11 | paraphrase | safe to arrive late at night with no fuss | 0.904 | 0.954 | 0.880 |
| h12 | paraphrase | photos didn't match what we found when we got there | 0.659 | 0.655 | 0.638 |
| h13 | paraphrase | cozy spot to curl up by the fire on a cold night | 0.579 | 0.558 | 0.426 |
| h14 | paraphrase | breakfast goodies waiting for us when we arrived | 0.773 | 0.559 | 0.804 |
| h15 | exact | Grove Park Inn | 0.838 | 0.847 | 0.890 |
| h16 | exact | Haywood Road | 0.958 | 0.861 | 0.887 |
| h17 | exact | Sierra Nevada brewery | 0.541 | 0.812 | 0.709 |
| h18 | exact | French Broad River | 0.891 | 0.798 | 0.882 |
| h19 | exact | Pisgah National Forest | 0.860 | 0.708 | 0.713 |
| h20 | exact | Black Mountain | 0.653 | 0.909 | 0.449 |
| h21 | exact | Wicked Weed | 0.486 | 0.908 | 0.282 |
| h22 | exact | Weaverville | 0.505 | 0.587 | 0.544 |
| h23 | exact | UNC Asheville | 0.405 | 0.797 | 0.167 |
| h24 | exact | Mission Hospital | 0.615 | 0.417 | 0.474 |
| h25 | exact | Orange Peel | 0.861 | 0.915 | 0.806 |
| h26 | exact | Sunny Point Cafe | 0.727 | 0.843 | 0.449 |
| h27 | exact | Folk Art Center | 0.000 | 0.467 | 0.000 |
| h28 | mixed | stroll to Biltmore Village without needing the car | 0.817 | 0.773 | 0.717 |
| h29 | mixed | near the Arboretum for long hikes | 0.802 | 0.537 | 0.929 |
| h30 | mixed | close to Grove Park Inn but peaceful at night | 0.816 | 0.807 | 0.772 |
| h31 | mixed | dog friendly near the French Broad River | 0.737 | 0.806 | 0.746 |
| h32 | mixed | walk to Haywood Road for dinner and drinks | 0.958 | 0.956 | 0.956 |
| h33 | mixed | quick drive to Bent Creek for mountain biking | 0.966 | 0.932 | 0.927 |
| h34 | mixed | historic neighborhood like Montford with character | 1.000 | 0.913 | 1.000 |
| h35 | mixed | comfortable stay for family visiting Mission Hospital | 0.690 | 0.572 | 0.980 |
| h36 | mixed | walking distance to a show at the Orange Peel | 1.000 | 0.936 | 1.000 |
| h37 | mixed | trip to the casino at Harrah's | 0.686 | 0.319 | 0.749 |
| h38 | mixed | brunch spots like Biscuit Head nearby | 0.412 | 0.697 | 0.467 |
| h39 | mixed | near the Botanical Gardens and the university | 0.520 | 0.860 | 0.464 |
| h40 | mixed | Blue Ridge Parkway drives up to Craggy Gardens | 0.740 | 0.673 | 0.769 |
