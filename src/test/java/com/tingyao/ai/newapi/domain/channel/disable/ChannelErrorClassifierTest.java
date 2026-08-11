package com.tingyao.ai.newapi.domain.channel.disable;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelErrorClassifierTest {

    private OptionService optionService;
    private ChannelErrorClassifier channelErrorClassifier;

    @BeforeEach
    void setUp() {
        optionService = mock(OptionService.class);
        channelErrorClassifier = new ChannelErrorClassifier(optionService);
    }

    @Test
    void shouldDisableShortCircuitsWhenDisabled() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("false"));
        ChannelDisableContext context = baseContextBuilder()
                .upstreamStatusCode(401)
                .autoBan(true)
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isFalse();
    }

    @Test
    void shouldDisableSkipsWhenAutoBanFalse() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        ChannelDisableContext context = baseContextBuilder()
                .upstreamStatusCode(401)
                .autoBan(false)
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isFalse();
    }

    @Test
    void shouldDisableTrueWhenChannelErrorPrefix() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        ChannelDisableContext context = baseContextBuilder()
                .autoBan(true)
                .upstreamErrorType("channel:invalid_key")
                .skipRetry(true)
                .build();
        // channel:* 前缀命中后应直接返回 true，不受 skipRetry 影响
        assertThat(channelErrorClassifier.shouldDisable(context)).isTrue();
    }

    @Test
    void shouldDisableSkipsWhenSkipRetryAndNotChannelError() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)).thenReturn(Optional.of("401"));
        ChannelDisableContext context = baseContextBuilder()
                .autoBan(true)
                .upstreamStatusCode(401)
                .skipRetry(true)
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isFalse();
    }

    @Test
    void shouldDisableTrueWhenStatusCodeInRange() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)).thenReturn(Optional.of("401,500-503"));
        ChannelDisableContext context = baseContextBuilder()
                .autoBan(true)
                .upstreamStatusCode(502)
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isTrue();
    }

    @Test
    void shouldDisableTrueWhenKeywordMatchesLowercase() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)).thenReturn(Optional.of(""));
        when(optionService.getValue("AutomaticDisableKeywords"))
                .thenReturn(Optional.of("Insufficient Balance\nQuota Exceeded"));
        ChannelDisableContext context = baseContextBuilder()
                .autoBan(true)
                .errorMessage("upstream returned INSUFFICIENT balance error")
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isTrue();
    }

    @Test
    void shouldDisableFalseWhenNoConditionMatches() {
        when(optionService.getValue("AutomaticDisableChannelEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)).thenReturn(Optional.of("401"));
        when(optionService.getValue("AutomaticDisableKeywords")).thenReturn(Optional.of("no_match"));
        ChannelDisableContext context = baseContextBuilder()
                .autoBan(true)
                .upstreamStatusCode(500)
                .errorMessage("normal failure")
                .build();
        assertThat(channelErrorClassifier.shouldDisable(context)).isFalse();
    }

    private ChannelDisableContext.Builder baseContextBuilder() {
        return ChannelDisableContext.builder()
                .channelId(1)
                .channelType(1)
                .channelName("test-channel");
    }
}
