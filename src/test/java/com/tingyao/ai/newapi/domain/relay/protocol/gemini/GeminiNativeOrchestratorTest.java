package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.override.StatusCodeMappingService;
import com.tingyao.ai.newapi.domain.relay.route.RelayContextFactory;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayBillingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPostActionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPrecheckService;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayViolationFeeService;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GeminiNativeOrchestratorTest {

    private final RelayContextFactory relayContextFactory = mock(RelayContextFactory.class);
    private final GeminiNativeAdapter geminiNativeAdapter = mock(GeminiNativeAdapter.class);
    private final RetryDecisionService retryDecisionService = mock(RetryDecisionService.class);
    private final RelayBillingService relayBillingService = mock(RelayBillingService.class);
    private final RelayPostActionService relayPostActionService = mock(RelayPostActionService.class);
    private final RelayPrecheckService relayPrecheckService = mock(RelayPrecheckService.class);
    private final RelayViolationFeeService relayViolationFeeService = mock(RelayViolationFeeService.class);
    private final RelayUsageAccountingService relayUsageAccountingService = mock(RelayUsageAccountingService.class);
    private final RelayStreamService relayStreamService = mock(RelayStreamService.class);
    private final RelayPerformanceSampler relayPerformanceSampler = mock(RelayPerformanceSampler.class);
    private final StatusCodeMappingService statusCodeMappingService = new StatusCodeMappingService(new ObjectMapper());
    private final ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
    private final ChannelAffinityService channelAffinityService = mock(ChannelAffinityService.class);
    private final ChannelAffinityObservationService channelAffinityObservationService = mock(ChannelAffinityObservationService.class);

    private GeminiNativeOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        when(retryDecisionService.canAttemptWithAutoGroup(any(), anyInt(), any())).thenReturn(true);
        orchestrator = new GeminiNativeOrchestrator(
                relayContextFactory,
                geminiNativeAdapter,
                retryDecisionService,
                relayBillingService,
                relayPostActionService,
                relayPrecheckService,
                relayViolationFeeService,
                relayUsageAccountingService,
                relayStreamService,
                relayPerformanceSampler,
                statusCodeMappingService,
                channelDisableTrigger,
                channelAffinityService,
                channelAffinityObservationService
        );
    }

    @Test
    void nonStreamSuccessShouldRecordPerf() {
        TokenContext tokenContext = tokenContext();
        GeminiNativeRequest request = geminiRequest(false);
        RelayContext context = relayContext(tokenContext, request.getRelayRequest());
        BillingSession session = mock(BillingSession.class);
        RelayHttpResponse response = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{}", "rid");
        RelayUsageSnapshot usage = new RelayUsageSnapshot(10, 20, 30);

        when(relayContextFactory.build(tokenContext, request.getRelayRequest(), 0, null)).thenReturn(context);
        when(relayBillingService.reserve(context)).thenReturn(session);
        when(geminiNativeAdapter.invokeGenerateContent(context)).thenReturn(response);
        when(retryDecisionService.shouldRetry(eq(200), any(), anyBoolean(), anyInt())).thenReturn(false);
        when(relayPostActionService.resolveNonStreamUsage(eq(context), eq(response))).thenReturn(usage);

        orchestrator.relayGenerateContent(tokenContext, request);

        verify(relayPerformanceSampler).recordNonStream(eq(context), anyLong(), eq(true), eq(20L));
    }

    @Test
    void nonStreamFailureShouldRecordPerf() {
        TokenContext tokenContext = tokenContext();
        GeminiNativeRequest request = geminiRequest(false);
        RelayContext context = relayContext(tokenContext, request.getRelayRequest());
        BillingSession session = mock(BillingSession.class);
        BusinessException exception = new BusinessException(ErrorCode.BAD_GATEWAY, "upstream error");

        when(relayContextFactory.build(tokenContext, request.getRelayRequest(), 0, null)).thenReturn(context);
        when(relayBillingService.reserve(context)).thenReturn(session);
        when(geminiNativeAdapter.invokeGenerateContent(context)).thenThrow(exception);
        when(retryDecisionService.shouldRetry(any(), eq(exception), anyBoolean(), anyInt())).thenReturn(false);

        assertThatThrownBy(() -> orchestrator.relayGenerateContent(tokenContext, request))
                .isInstanceOf(BusinessException.class);

        verify(relayPerformanceSampler).recordNonStream(eq(context), anyLong(), eq(false), eq(0L));
    }

    @Test
    void streamSuccessShouldBuildResponseWithStartTime() {
        TokenContext tokenContext = tokenContext();
        GeminiNativeRequest request = geminiRequest(true);
        RelayContext context = relayContext(tokenContext, request.getRelayRequest());
        BillingSession session = mock(BillingSession.class);
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.buffered(HttpStatus.OK, new HttpHeaders(), "", "", "");

        when(relayContextFactory.build(tokenContext, request.getRelayRequest(), 0, null)).thenReturn(context);
        when(relayBillingService.reserve(context)).thenReturn(session);
        when(geminiNativeAdapter.openGenerateContentStream(context)).thenReturn(upstreamResponse);

        orchestrator.relayStreamGenerateContent(tokenContext, request);

        verify(relayStreamService).buildStreamResponse(eq(context), eq(upstreamResponse), eq(session), anyLong());
    }

    @Test
    void streamFailureShouldRecordPerf() {
        TokenContext tokenContext = tokenContext();
        GeminiNativeRequest request = geminiRequest(true);
        RelayContext context = relayContext(tokenContext, request.getRelayRequest());
        BillingSession session = mock(BillingSession.class);
        BusinessException exception = new BusinessException(ErrorCode.BAD_GATEWAY, "upstream error");

        when(relayContextFactory.build(tokenContext, request.getRelayRequest(), 0, null)).thenReturn(context);
        when(relayBillingService.reserve(context)).thenReturn(session);
        when(geminiNativeAdapter.openGenerateContentStream(context)).thenThrow(exception);

        assertThatThrownBy(() -> orchestrator.relayStreamGenerateContent(tokenContext, request))
                .isInstanceOf(BusinessException.class);

        verify(relayPerformanceSampler).recordStream(eq(context), anyLong(), eq(0L), eq(false), eq(0L));
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 1, "token", 10000, 0, false, false, null, "default", false, null, -1L, false);
    }

    private GeminiNativeRequest geminiRequest(boolean stream) {
        RelayChatCompletionRequest chatRequest = new RelayChatCompletionRequest();
        chatRequest.setModel("gemini-pro");
        ValidatedRelayChatRequest validated = new ValidatedRelayChatRequest(chatRequest, null, new byte[0]);
        return new GeminiNativeRequest("gemini-pro", stream ? "streamGenerateContent" : "generateContent", stream, validated);
    }

    private RelayContext relayContext(TokenContext tokenContext, ValidatedRelayChatRequest request) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(10);
        return new RelayContext(tokenContext, request, "default", "gemini-pro", "gemini-pro", 0, new AbilityEntity(), channel);
    }
}
