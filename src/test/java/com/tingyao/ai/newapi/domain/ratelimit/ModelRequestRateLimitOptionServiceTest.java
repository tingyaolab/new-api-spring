package com.tingyao.ai.newapi.domain.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ModelRequestRateLimitOptionKeys;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelRequestRateLimitOptionServiceTest {

    @Test
    void shouldLoadDefaultsWhenOptionsAreMissing() {
        OptionService optionService = mock(OptionService.class);
        ModelRequestRateLimitOptionService rateLimitOptionService = new ModelRequestRateLimitOptionService(
                optionService,
                new ObjectMapper()
        );

        ModelRequestRateLimitProperties properties = rateLimitOptionService.loadProperties();

        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getDurationMinutes()).isEqualTo(1);
        assertThat(properties.getTotalMaxCount()).isZero();
        assertThat(properties.getSuccessMaxCount()).isEqualTo(1000);
        assertThat(properties.getGroupThresholds()).isEmpty();
    }

    @Test
    void shouldParseGroupThresholds() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(ModelRequestRateLimitOptionKeys.GROUP))
                .thenReturn(Optional.of("{\"vip\":[10,20]}"));
        ModelRequestRateLimitOptionService rateLimitOptionService = new ModelRequestRateLimitOptionService(
                optionService,
                new ObjectMapper()
        );

        ModelRequestRateLimitProperties properties = rateLimitOptionService.loadProperties();

        assertThat(properties.getGroupThresholds()).containsKey("vip");
        assertThat(properties.getGroupThresholds().get("vip").getTotalMaxCount()).isEqualTo(10);
        assertThat(properties.getGroupThresholds().get("vip").getSuccessMaxCount()).isEqualTo(20);
    }

    @Test
    void shouldUseGoCompatibleParserForNullAndExtraGroupLimits() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(ModelRequestRateLimitOptionKeys.GROUP))
                .thenReturn(Optional.of("{\"vip\":[10,20,30]}"));
        ModelRequestRateLimitOptionService rateLimitOptionService = new ModelRequestRateLimitOptionService(
                optionService,
                new ObjectMapper()
        );

        ModelRequestRateLimitProperties properties = rateLimitOptionService.loadProperties();

        assertThat(properties.getGroupThresholds().get("vip").getTotalMaxCount()).isEqualTo(10);
        assertThat(properties.getGroupThresholds().get("vip").getSuccessMaxCount()).isEqualTo(20);
    }
}
