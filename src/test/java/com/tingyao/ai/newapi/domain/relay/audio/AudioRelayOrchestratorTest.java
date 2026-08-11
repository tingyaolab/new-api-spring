package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartHttpServletRequest;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AudioRelayOrchestratorTest {

    @Test
    void multipartFallbackUsageIsSharedBySettlementAccountingAndLog() {
        AudioRelayContextFactory contextFactory = mock(AudioRelayContextFactory.class);
        OpenAiCompatibleAdapter adapter = mock(OpenAiCompatibleAdapter.class);
        AudioRelayBillingService billingService = mock(AudioRelayBillingService.class);
        AudioRelayUsageExtractor usageExtractor = mock(AudioRelayUsageExtractor.class);
        AudioRelayUsageCalculator usageCalculator = mock(AudioRelayUsageCalculator.class);
        AudioRelayLogRecordService logRecordService = mock(AudioRelayLogRecordService.class);
        RelayUsageAccountingService usageAccountingService = mock(RelayUsageAccountingService.class);
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        AudioRelayOrchestrator orchestrator = new AudioRelayOrchestrator(
                contextFactory, adapter, billingService, usageExtractor, usageCalculator,
                logRecordService, usageAccountingService, channelDisableTrigger);
        TokenContext tokenContext = tokenContext();
        ValidatedAudioRelayRequest request = new ValidatedAudioRelayRequest(
                AudioRelayMode.TRANSCRIPTION, "whisper-1", "json");
        AudioRelayContext context = context(tokenContext, request, true);
        MockMultipartHttpServletRequest multipartRequest = new MockMultipartHttpServletRequest();
        AudioRelayUsageSnapshot requestEstimate = new AudioRelayUsageSnapshot(0, 0, 33, 0, 33);
        BillingSession billingSession = billingSession();

        when(contextFactory.build(tokenContext, request)).thenReturn(context);
        when(contextFactory.build(eq(tokenContext), eq(request), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any())).thenReturn(context);
        when(usageCalculator.estimateMultipartRequest(multipartRequest)).thenReturn(requestEstimate);
        when(billingService.reserve(context, requestEstimate)).thenReturn(billingSession);
        when(adapter.invokeAudioMultipart(context, multipartRequest))
                .thenReturn(new RelayHttpResponse(HttpStatus.OK, HttpHeaders.EMPTY, "{\"text\":\"ok\"}", null));
        when(usageCalculator.resolveMultipartUsage(null, requestEstimate)).thenReturn(requestEstimate);
        when(billingService.settle(billingSession, requestEstimate)).thenReturn(33);

        orchestrator.relayMultipart(tokenContext, request, multipartRequest);

        verify(billingService).settle(billingSession, requestEstimate);
        verify(usageAccountingService).recordSettledUsage(context, 33);
        verify(logRecordService).recordConsume(eq(context), eq(requestEstimate), eq(33), anyLong());
    }

    @Test
    void unsuccessfulSpeechResponseRefundsWithoutSuccessfulUsageFallback() {
        AudioRelayContextFactory contextFactory = mock(AudioRelayContextFactory.class);
        OpenAiCompatibleAdapter adapter = mock(OpenAiCompatibleAdapter.class);
        AudioRelayBillingService billingService = mock(AudioRelayBillingService.class);
        AudioRelayUsageExtractor usageExtractor = mock(AudioRelayUsageExtractor.class);
        AudioRelayUsageCalculator usageCalculator = mock(AudioRelayUsageCalculator.class);
        AudioRelayLogRecordService logRecordService = mock(AudioRelayLogRecordService.class);
        RelayUsageAccountingService usageAccountingService = mock(RelayUsageAccountingService.class);
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        AudioRelayOrchestrator orchestrator = new AudioRelayOrchestrator(
                contextFactory, adapter, billingService, usageExtractor, usageCalculator,
                logRecordService, usageAccountingService, channelDisableTrigger);
        TokenContext tokenContext = tokenContext();
        ValidatedAudioRelayRequest request = new ValidatedAudioRelayRequest(
                AudioRelayMode.SPEECH, "tts-1", "mp3", "hello", "{}");
        AudioRelayContext context = context(tokenContext, request, true);
        AudioRelayUsageSnapshot requestEstimate = new AudioRelayUsageSnapshot(5, 0, 0, 0, 5);
        BillingSession billingSession = billingSession();

        when(contextFactory.build(tokenContext, request)).thenReturn(context);
        when(contextFactory.build(eq(tokenContext), eq(request), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any())).thenReturn(context);
        when(usageCalculator.estimateSpeechRequest(request)).thenReturn(requestEstimate);
        when(billingService.reserve(context, requestEstimate)).thenReturn(billingSession);
        when(adapter.invokeAudioSpeech(context))
                .thenReturn(new RelayHttpResponse(HttpStatus.BAD_GATEWAY, HttpHeaders.EMPTY, "upstream failed", null));

        orchestrator.relaySpeech(tokenContext, request);

        verify(billingService).refund(billingSession);
        verify(usageCalculator, never()).resolveSpeechUsage(request, null);
        verify(billingService, never()).settle(billingSession, requestEstimate);
        verify(usageAccountingService, never()).recordSettledUsage(context, 0);
        verify(channelDisableTrigger, times(4)).triggerAsyncOnUpstreamStatus(eq(context.getSelectedChannel()), eq(true),
                org.mockito.ArgumentMatchers.isNull(), eq(HttpStatus.BAD_GATEWAY.value()), eq("upstream failed"));
    }

    private AudioRelayContext context(TokenContext tokenContext, ValidatedAudioRelayRequest request) {
        return context(tokenContext, request, false);
    }

    private AudioRelayContext context(TokenContext tokenContext, ValidatedAudioRelayRequest request, boolean multiKey) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(10);
        channel.setType(1);
        return new AudioRelayContext(tokenContext, request, "default", request.getModel(), request.getModel(), null,
                channel, null, multiKey);
    }

    private BillingSession billingSession() {
        return new BillingSession(1, 2, new BillingSnapshot(
                "audio-model", "default", 1, 0, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, 1));
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 2, "token", 100, 0, false,
                false, "", "default", false, null, -1L, false);
    }
}
