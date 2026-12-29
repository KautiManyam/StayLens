package com.staylens.search;

import com.staylens.search.HybridSearchRepository.Fusion;

/**
 * Ranking knobs for one search mode.
 *
 * @param depth     candidate reviews each ranking (FTS, vector) contributes before fusion
 * @param fusion    RRF constant and per-ranking weights
 * @param rollupN   how many of a listing's best reviews count toward its score
 * @param decay     weight of the i-th counted review is decay^i (1.0 = plain sum, small = mostly the best one)
 */
public record SearchTuning(int depth, Fusion fusion, int rollupN, double decay) {

    /** The original configuration (before `tune`): depth 100, plain RRF, sum of the top 3 reviews. */
    public static final SearchTuning ORIGINAL = new SearchTuning(100, Fusion.STANDARD, 3, 1.0);

    /** Max fused reviews considered for the listing roll-up. */
    public int fusedLimit() {
        return depth * 3;
    }

    public double rollup(double[] bestFirst) {
        double s = 0, w = 1;
        for (int i = 0; i < Math.min(rollupN, bestFirst.length); i++) {
            s += w * bestFirst[i];
            w *= decay;
        }
        return s;
    }

    public String label() {
        return "depth=%d k=%d wF=%s wV=%s top%d decay=%s".formatted(depth, fusion.k(),
                trim(fusion.wFts()), trim(fusion.wVec()), rollupN, trim(decay));
    }

    private static String trim(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }
}
