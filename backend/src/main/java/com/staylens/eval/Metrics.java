package com.staylens.eval;

import java.util.List;
import java.util.Map;
import java.util.Random;

/** IR metrics over graded judgments (0 = not relevant, 1 = partially, 2 = highly relevant). */
public final class Metrics {

    private Metrics() {}

    /** nDCG@k with exponential gain (2^rel - 1) / log2(rank + 1). Unjudged items count as 0. */
    public static double ndcgAtK(List<Long> ranked, Map<Long, Integer> qrels, int k) {
        double dcg = 0;
        for (int i = 0; i < Math.min(k, ranked.size()); i++) {
            int rel = qrels.getOrDefault(ranked.get(i), 0);
            dcg += (Math.pow(2, rel) - 1) / log2(i + 2);
        }
        List<Integer> ideal = qrels.values().stream().sorted((a, b) -> b - a).limit(k).toList();
        double idcg = 0;
        for (int i = 0; i < ideal.size(); i++) {
            idcg += (Math.pow(2, ideal.get(i)) - 1) / log2(i + 2);
        }
        return idcg == 0 ? 0 : dcg / idcg;
    }

    /** Reciprocal rank of the first item with grade >= minGrade (0 if none in the list). */
    public static double reciprocalRank(List<Long> ranked, Map<Long, Integer> qrels, int minGrade) {
        for (int i = 0; i < ranked.size(); i++) {
            if (qrels.getOrDefault(ranked.get(i), 0) >= minGrade) return 1.0 / (i + 1);
        }
        return 0;
    }

    public static double mean(double[] xs) {
        double s = 0;
        for (double x : xs) s += x;
        return xs.length == 0 ? 0 : s / xs.length;
    }

    /**
     * Two-sided paired randomization (sign-flip) test on per-query differences.
     * Returns the p-value for "mean(a) == mean(b)".
     */
    public static double pairedRandomizationP(double[] a, double[] b, int iterations, long seed) {
        int n = a.length;
        double[] d = new double[n];
        for (int i = 0; i < n; i++) d[i] = a[i] - b[i];
        double observed = Math.abs(mean(d));
        Random rnd = new Random(seed);
        int extreme = 0;
        for (int it = 0; it < iterations; it++) {
            double s = 0;
            for (double x : d) s += rnd.nextBoolean() ? x : -x;
            if (Math.abs(s / n) >= observed - 1e-12) extreme++;
        }
        return (extreme + 1.0) / (iterations + 1.0);
    }

    /** Cohen's kappa for two raters over the same items with categories 0..maxGrade. */
    public static double cohensKappa(int[] r1, int[] r2, int maxGrade) {
        int n = r1.length, c = maxGrade + 1;
        if (n == 0) return Double.NaN;
        double[][] m = new double[c][c];
        for (int i = 0; i < n; i++) m[r1[i]][r2[i]]++;
        double po = 0, pe = 0;
        for (int i = 0; i < c; i++) {
            po += m[i][i];
            double row = 0, col = 0;
            for (int j = 0; j < c; j++) {
                row += m[i][j];
                col += m[j][i];
            }
            pe += (row / n) * (col / n);
        }
        po /= n;
        return pe == 1 ? 1 : (po - pe) / (1 - pe);
    }

    private static double log2(double x) {
        return Math.log(x) / Math.log(2);
    }
}
