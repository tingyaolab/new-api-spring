package com.tingyao.ai.newapi.support.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class TotpCodeValidatorTest {

    @Test
    void shouldValidateRfc6238Sha1SixDigitCode() {
        Clock clock = Clock.fixed(Instant.ofEpochSecond(59L), ZoneOffset.UTC);
        TotpCodeValidator validator = new TotpCodeValidator(clock);

        boolean valid = validator.isValid("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "287082");

        assertThat(valid).isTrue();
    }

    @Test
    void shouldRejectNonNumericOrWrongLengthCode() {
        TotpCodeValidator validator = new TotpCodeValidator(Clock.systemUTC());

        assertThat(validator.isValid("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "12345")).isFalse();
        assertThat(validator.isValid("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "abcdef")).isFalse();
    }
}
