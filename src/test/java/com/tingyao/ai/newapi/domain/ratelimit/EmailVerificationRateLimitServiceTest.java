package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.ratelimit.model.EmailVerificationRateLimitResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class EmailVerificationRateLimitServiceTest {

    @Test
    void allowsTwoRequestsThenRejectsThirdRequestInMemory() {
        NewApiProperties properties = new NewApiProperties();
        properties.getRedis().setEnabled(false);
        InMemoryRateLimitWindow inMemoryRateLimitWindow = new InMemoryRateLimitWindow(
                Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneOffset.UTC));
        EmailVerificationRateLimitService service = new EmailVerificationRateLimitService(
                properties,
                inMemoryRateLimitWindow,
                mock(ObjectProvider.class)
        );

        EmailVerificationRateLimitResult first = service.tryAcquire("203.0.113.8");
        EmailVerificationRateLimitResult second = service.tryAcquire("203.0.113.8");
        EmailVerificationRateLimitResult third = service.tryAcquire("203.0.113.8");

        assertThat(first.isAllowed()).isTrue();
        assertThat(second.isAllowed()).isTrue();
        assertThat(third.isAllowed()).isFalse();
        assertThat(third.getWaitSeconds()).isZero();
    }
}
