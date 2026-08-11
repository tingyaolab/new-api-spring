package com.tingyao.ai.newapi.domain.token.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TokenLikePatternTest {

    @Test
    void escapesLiteralLikeCharactersWithoutAddingWildcards() {
        assertThat(TokenLikePattern.sanitize("key_a!b")).isEqualTo("key!_a!!b");
    }

    @Test
    void rejectsUnsafeWildcardPatterns() {
        assertThatThrownBy(() -> TokenLikePattern.sanitize("%%abc")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> TokenLikePattern.sanitize("%a")).isInstanceOf(RuntimeException.class);
    }
}
