package com.tingyao.ai.newapi.domain.auth.oauth;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.assertj.core.api.Assertions.assertThat;

class OAuthStateGeneratorTest {

    @Test
    void generatesTwelveCharacterAlphanumericState() {
        OAuthStateGenerator generator = new OAuthStateGenerator(new SecureRandom());

        String state = generator.generate();

        assertThat(state).matches("[A-Za-z0-9]{12}");
    }
}
