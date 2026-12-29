package com.staylens.eval;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MetricsTest {

    @Test
    void perfectRankingHasNdcgOne() {
        Map<Long, Integer> q = Map.of(1L, 2, 2L, 1, 3L, 0);
        assertThat(Metrics.ndcgAtK(List.of(1L, 2L, 3L), q, 10)).isCloseTo(1.0, within(1e-12));
    }

    @Test
    void ndcgMatchesHandComputation() {
        // ranked: [rel0, rel2, rel1]; DCG = 0 + 3/log2(3) + 1/log2(4); IDCG = 3/log2(2) + 1/log2(3)
        Map<Long, Integer> q = Map.of(1L, 0, 2L, 2, 3L, 1);
        double dcg = 3 / (Math.log(3) / Math.log(2)) + 1 / 2.0;
        double idcg = 3 + 1 / (Math.log(3) / Math.log(2));
        assertThat(Metrics.ndcgAtK(List.of(1L, 2L, 3L), q, 10)).isCloseTo(dcg / idcg, within(1e-12));
    }

    @Test
    void ndcgCutsAtKAndTreatsUnjudgedAsZero() {
        Map<Long, Integer> q = Map.of(9L, 2);
        assertThat(Metrics.ndcgAtK(List.of(1L, 2L, 9L), q, 2)).isZero();
        assertThat(Metrics.ndcgAtK(List.of(1L, 2L), Map.of(), 10)).isZero();
    }

    @Test
    void reciprocalRank() {
        Map<Long, Integer> q = Map.of(1L, 1, 2L, 2);
        assertThat(Metrics.reciprocalRank(List.of(5L, 1L, 2L), q, 2)).isEqualTo(1.0 / 3);
        assertThat(Metrics.reciprocalRank(List.of(5L, 1L, 2L), q, 1)).isEqualTo(0.5);
        assertThat(Metrics.reciprocalRank(List.of(5L), q, 1)).isZero();
    }

    @Test
    void kappa() {
        assertThat(Metrics.cohensKappa(new int[]{0, 1, 2, 2}, new int[]{0, 1, 2, 2}, 2)).isEqualTo(1.0);
        assertThat(Metrics.cohensKappa(new int[]{0, 0, 1, 1}, new int[]{0, 1, 0, 1}, 2)).isCloseTo(0.0, within(1e-12));
    }

    @Test
    void randomizationTest() {
        double[] a = new double[30], b = new double[30];
        for (int i = 0; i < 30; i++) { a[i] = 0.8; b[i] = 0.2; }
        assertThat(Metrics.pairedRandomizationP(a, b, 5_000, 1)).isLessThan(0.001);
        assertThat(Metrics.pairedRandomizationP(a, a.clone(), 1_000, 1)).isEqualTo(1.0);
    }
}
