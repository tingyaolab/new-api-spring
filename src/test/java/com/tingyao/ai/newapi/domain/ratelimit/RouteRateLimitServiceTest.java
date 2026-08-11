package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RouteRateLimitServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC);

    @Test
    void shouldLimitGlobalApiByClientIp() {
        NewApiProperties properties = new NewApiProperties();
        properties.getRateLimit().setGlobalApiMaxRequests(1);
        properties.getRateLimit().setGlobalApiDurationSeconds(60);
        RouteRateLimitService rateLimitService = buildService(properties);

        boolean firstRequest = rateLimitService.allowGlobalApi("127.0.0.1");
        boolean secondRequest = rateLimitService.allowGlobalApi("127.0.0.1");
        boolean otherIpRequest = rateLimitService.allowGlobalApi("127.0.0.2");

        assertThat(firstRequest).isTrue();
        assertThat(secondRequest).isFalse();
        assertThat(otherIpRequest).isTrue();
    }

    @Test
    void shouldLimitSearchByUserId() {
        NewApiProperties properties = new NewApiProperties();
        properties.getRateLimit().setSearchMaxRequests(1);
        properties.getRateLimit().setSearchDurationSeconds(60);
        RouteRateLimitService rateLimitService = buildService(properties);

        boolean firstRequest = rateLimitService.allowSearch(7);
        boolean secondRequest = rateLimitService.allowSearch(7);
        boolean otherUserRequest = rateLimitService.allowSearch(8);

        assertThat(firstRequest).isTrue();
        assertThat(secondRequest).isFalse();
        assertThat(otherUserRequest).isTrue();
    }

    @Test
    void shouldSkipCriticalLimitWhenDisabled() {
        NewApiProperties properties = new NewApiProperties();
        properties.getRateLimit().setCriticalEnabled(false);
        properties.getRateLimit().setCriticalMaxRequests(1);
        RouteRateLimitService rateLimitService = buildService(properties);

        boolean firstRequest = rateLimitService.allowCritical("127.0.0.1");
        boolean secondRequest = rateLimitService.allowCritical("127.0.0.1");

        assertThat(firstRequest).isTrue();
        assertThat(secondRequest).isTrue();
    }

    private RouteRateLimitService buildService(NewApiProperties properties) {
        ObjectProvider<StringRedisTemplate> redisTemplateProvider = mock(ObjectProvider.class);
        when(redisTemplateProvider.getIfAvailable()).thenReturn(null);
        return new RouteRateLimitService(
                properties,
                new InMemoryRateLimitWindow(FIXED_CLOCK),
                redisTemplateProvider,
                FIXED_CLOCK
        );
    }
}
