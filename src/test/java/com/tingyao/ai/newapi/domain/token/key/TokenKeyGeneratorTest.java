package com.tingyao.ai.newapi.domain.token.key;

import java.security.SecureRandom;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenKeyGeneratorTest {

    @Test
    void generatesBareKeyCompatibleWithGoTokenStorage() {
        TokenKeyGenerator tokenKeyGenerator = new TokenKeyGenerator(new SecureRandom());

        GeneratedToken generatedToken = tokenKeyGenerator.generate();

        assertThat(generatedToken.getRawKey()).matches("[A-Za-z0-9]{48}");
        assertThat(generatedToken.getKeyPrefix()).isEqualTo(generatedToken.getRawKey().substring(0, 12));
    }
}
