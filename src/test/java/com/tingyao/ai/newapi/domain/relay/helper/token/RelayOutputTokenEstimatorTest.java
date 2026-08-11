package com.tingyao.ai.newapi.domain.relay.helper.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RelayOutputTokenEstimatorTest {

    @Test
    void followsGoGeminiCharacterWeightRules() {
        RelayOutputTokenEstimator estimator = new RelayOutputTokenEstimator();

        int tokens = estimator.estimateByModel("gemini-2.5-pro", "abc123 中\n@");

        assertThat(tokens).isEqualTo(9);
    }

    @Test
    void returnsZeroForEmptyOutput() {
        RelayOutputTokenEstimator estimator = new RelayOutputTokenEstimator();

        assertThat(estimator.estimateByModel("gemini-2.5-pro", "")).isZero();
    }
}
