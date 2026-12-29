package com.staylens.search;

import com.staylens.search.HybridSearchRepository.Fusion;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SearchTuningTest {

    @Test
    void originalIsPlainSumOfTopThree() {
        assertThat(SearchTuning.ORIGINAL.rollup(new double[]{0.5, 0.25, 0.125, 1.0}))
                .isCloseTo(0.875, within(1e-12));
        assertThat(SearchTuning.ORIGINAL.fusion()).isEqualTo(Fusion.STANDARD);
        assertThat(SearchTuning.ORIGINAL.depth()).isEqualTo(100);
        assertThat(SearchTuning.ORIGINAL.fusedLimit()).isEqualTo(300);
    }

    @Test
    void decayWeightsLaterReviewsLess() {
        var t = new SearchTuning(100, Fusion.STANDARD, 3, 0.5);
        assertThat(t.rollup(new double[]{1.0, 1.0, 1.0})).isCloseTo(1.75, within(1e-12));
    }

    @Test
    void fewerReviewsThanNIsFine() {
        var t = new SearchTuning(100, Fusion.STANDARD, 10, 1.0);
        assertThat(t.rollup(new double[]{0.2})).isCloseTo(0.2, within(1e-12));
        assertThat(t.rollup(new double[]{})).isZero();
    }

    @Test
    void topOneIsMax() {
        var t = new SearchTuning(100, Fusion.STANDARD, 1, 1.0);
        assertThat(t.rollup(new double[]{0.3, 0.2})).isCloseTo(0.3, within(1e-12));
    }

    @Test
    void labelIsReadable() {
        assertThat(new SearchTuning(300, new Fusion(10, 1.0, 1.5), 5, 0.5).label())
                .isEqualTo("depth=300 k=10 wF=1 wV=1.5 top5 decay=0.5");
    }
}
