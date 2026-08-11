package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.common.context.TokenContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ListOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelRequestRateLimitServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC);

    @Test
    void shouldSkipLimitWhenDisabled() {
        ModelRequestRateLimitService rateLimitService = buildService(new ModelRequestRateLimitProperties(
                false,
                1,
                1,
                1,
                Map.of()
        ));

        ModelRequestRateLimitDecision firstDecision = rateLimitService.checkBeforeRequest(tokenContext(1, "default", null));
        ModelRequestRateLimitDecision secondDecision = rateLimitService.checkBeforeRequest(tokenContext(1, "default", null));

        assertThat(firstDecision.isAllowed()).isTrue();
        assertThat(secondDecision.isAllowed()).isTrue();
    }

    @Test
    void shouldShareCountByUserId() {
        ModelRequestRateLimitService rateLimitService = buildService(new ModelRequestRateLimitProperties(
                true,
                1,
                1,
                1000,
                Map.of()
        ));

        ModelRequestRateLimitDecision firstDecision = rateLimitService.checkBeforeRequest(tokenContext(7, "default", null));
        ModelRequestRateLimitDecision secondDecision = rateLimitService.checkBeforeRequest(tokenContext(7, "vip", null));

        assertThat(firstDecision.isAllowed()).isTrue();
        assertThat(secondDecision.isAllowed()).isFalse();
    }

    @Test
    void shouldUseTokenGroupBeforeUserGroup() {
        ModelRequestRateLimitService rateLimitService = buildService(new ModelRequestRateLimitProperties(
                true,
                1,
                100,
                1000,
                Map.of(
                        "vip", new ModelRequestRateLimitThreshold(1, 1000),
                        "default", new ModelRequestRateLimitThreshold(100, 1000)
                )
        ));

        TokenContext tokenContext = tokenContext(9, "default", "vip");
        ModelRequestRateLimitDecision firstDecision = rateLimitService.checkBeforeRequest(tokenContext);
        ModelRequestRateLimitDecision secondDecision = rateLimitService.checkBeforeRequest(tokenContext);

        assertThat(firstDecision.isAllowed()).isTrue();
        assertThat(secondDecision.isAllowed()).isFalse();
    }

    @Test
    void shouldTrimRedisSuccessTimestampsToSuccessThreshold() {
        ModelRequestRateLimitOptionService optionService = mock(ModelRequestRateLimitOptionService.class);
        when(optionService.loadProperties()).thenReturn(new ModelRequestRateLimitProperties(
                true,
                1,
                0,
                2,
                Map.of()
        ));
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ListOperations<String, String> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        ObjectProvider<StringRedisTemplate> redisTemplateProvider = mock(ObjectProvider.class);
        when(redisTemplateProvider.getIfAvailable()).thenReturn(redisTemplate);
        ModelRequestRateLimitService rateLimitService = new ModelRequestRateLimitService(
                optionService,
                new InMemoryRateLimitWindow(FIXED_CLOCK),
                redisTemplateProvider,
                FIXED_CLOCK
        );

        rateLimitService.recordSuccessfulRequest(tokenContext(7, "default", null));

        // The retained Redis list must stay bounded by the configured success threshold.
        verify(listOperations).leftPush("rateLimit:MRRLS:7", "1000");
        verify(listOperations).trim("rateLimit:MRRLS:7", 0, 1);
    }

    private ModelRequestRateLimitService buildService(ModelRequestRateLimitProperties properties) {
        ModelRequestRateLimitOptionService optionService = mock(ModelRequestRateLimitOptionService.class);
        when(optionService.loadProperties()).thenReturn(properties);
        ObjectProvider<StringRedisTemplate> redisTemplateProvider = mock(ObjectProvider.class);
        when(redisTemplateProvider.getIfAvailable()).thenReturn(null);
        return new ModelRequestRateLimitService(
                optionService,
                new InMemoryRateLimitWindow(FIXED_CLOCK),
                redisTemplateProvider,
                FIXED_CLOCK
        );
    }

    private TokenContext tokenContext(Integer userId, String userGroup, String tokenGroup) {
        return new TokenContext(
                1,
                userId,
                "test-token",
                100,
                0,
                false,
                false,
                "",
                userGroup,
                tokenGroup,
                false,
                null,
                -1L,
                false
        );
    }
}
