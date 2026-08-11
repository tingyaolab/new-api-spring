package com.tingyao.ai.newapi.domain.model.matching;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ModelNameMatchingNormalizerTest {

    private final ModelNameMatchingNormalizer normalizer = new ModelNameMatchingNormalizer();

    @Test
    void normalizesGoThinkingBudgetAndGizmoVariants() {
        assertThat(normalizer.normalize("gemini-2.5-flash-lite-thinking-1024"))
                .isEqualTo("gemini-2.5-flash-lite-thinking-*");
        assertThat(normalizer.normalize("gemini-2.5-flash-thinking-2048"))
                .isEqualTo("gemini-2.5-flash-thinking-*");
        assertThat(normalizer.normalize("gemini-2.5-pro-thinking-4096"))
                .isEqualTo("gemini-2.5-pro-thinking-*");
        assertThat(normalizer.normalize("gpt-4-gizmo-user-1")).isEqualTo("gpt-4-gizmo-*");
        assertThat(normalizer.normalize("gpt-4o-gizmo-user-2")).isEqualTo("gpt-4o-gizmo-*");
    }

    @Test
    void keepsUnmatchedModelNameUnchanged() {
        assertThat(normalizer.normalize("gpt-4o")).isEqualTo("gpt-4o");
        assertThat(normalizer.normalize(null)).isNull();
    }
}
