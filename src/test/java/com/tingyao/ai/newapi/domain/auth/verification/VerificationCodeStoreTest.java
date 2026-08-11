package com.tingyao.ai.newapi.domain.auth.verification;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class VerificationCodeStoreTest {

    @Test
    void supportsEmailAndPasswordResetPurposesWithoutConsumingOnVerification() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        VerificationCodeStore codeStore = new VerificationCodeStore(clock);

        String emailCode = codeStore.generateAndRegister("alice@example.com", 6, "v");
        String resetCode = codeStore.generateAndRegister("alice@example.com", 0, "r");

        assertThat(emailCode).matches("[0-9a-f]{6}");
        assertThat(resetCode).matches("[0-9a-f]{32}");
        assertThat(codeStore.isCodeValid("alice@example.com", emailCode, "v")).isTrue();
        assertThat(codeStore.isCodeValid("alice@example.com", resetCode, "r")).isTrue();
        assertThat(codeStore.isCodeValid("alice@example.com", resetCode, "v")).isFalse();
    }

    @Test
    void deleteConsumesPasswordResetCode() {
        VerificationCodeStore codeStore = new VerificationCodeStore(
                Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneId.of("UTC"))
        );
        String resetCode = codeStore.generateAndRegister("alice@example.com", 0, "r");

        codeStore.delete("alice@example.com", "r");

        assertThat(codeStore.isCodeValid("alice@example.com", resetCode, "r")).isFalse();
    }

    @Test
    void verificationCodeExpiresAtTenMinuteBoundary() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        VerificationCodeStore codeStore = new VerificationCodeStore(clock);
        String code = codeStore.generateAndRegister("alice@example.com", 6, "v");

        clock.setInstant(Instant.parse("2026-07-26T00:10:00Z"));

        assertThat(codeStore.isCodeValid("alice@example.com", code, "v")).isFalse();
    }

    private static class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
