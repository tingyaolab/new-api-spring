package com.tingyao.ai.newapi.domain.relay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.override.StatusCodeMappingService;
import com.tingyao.ai.newapi.domain.relay.route.RelayContextFactory;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelayOrchestratorTest {

    private final RelayContextFactory relayContextFactory = mock(RelayContextFactory.class);
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter = mock(OpenAiCompatibleAdapter.class);
    private final RelayPostActionService relayPostActionService = mock(RelayPostActionService.class);
    private final RelayStreamService relayStreamService = mock(RelayStreamService.class);
    private final OptionService optionService = mock(OptionService.class);
    private final RetryDecisionService retryDecisionService = new RetryDecisionService(optionService);
    private final RelayBillingService relayBillingService = mock(RelayBillingService.class);
    private final RelayPrecheckService relayPrecheckService = mock(RelayPrecheckService.class);
    private final RelayViolationFeeService relayViolationFeeService = mock(RelayViolationFeeService.class);
    private final RelayUsageAccountingService relayUsageAccountingService = mock(RelayUsageAccountingService.class);
    private final RelayPerformanceSampler relayPerformanceSampler = mock(RelayPerformanceSampler.class);
    private final ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
    private final ChannelAffinityService channelAffinityService = mock(ChannelAffinityService.class);
    private final ChannelAffinityObservationService channelAffinityObservationService = mock(ChannelAffinityObservationService.class);
    private final StatusCodeMappingService statusCodeMappingService = new StatusCodeMappingService(new ObjectMapper());
    private final RelayOrchestrator relayOrchestrator = new RelayOrchestrator(
            relayContextFactory,
            openAiCompatibleAdapter,
            relayPostActionService,
            relayStreamService,
            retryDecisionService,
            relayBillingService,
            relayPrecheckService,
            relayViolationFeeService,
            relayUsageAccountingService,
            relayPerformanceSampler,
            channelDisableTrigger,
            channelAffinityService,
            channelAffinityObservationService,
            statusCodeMappingService
    );

    @Test
    void relayChatCompletionReservesOnceAndSettlesAfterRetrySuccess() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext firstContext = relayContext(tokenContext, request, 0, 100);
        RelayContext secondContext = relayContext(tokenContext, request, 1, 101);
        BillingSession billingSession = mock(BillingSession.class);
        RelayHttpResponse retryableResponse = response(HttpStatus.SERVICE_UNAVAILABLE, "{}");
        RelayHttpResponse successResponse = response(HttpStatus.OK, "{\"usage\":{\"total_tokens\":140}}");
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 40, 140);

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(firstContext);
        when(relayContextFactory.build(tokenContext, request, 1, null)).thenReturn(secondContext);
        when(relayBillingService.reserve(firstContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(firstContext)).thenReturn(retryableResponse);
        when(openAiCompatibleAdapter.invoke(secondContext)).thenReturn(successResponse);
        when(relayPostActionService.resolveNonStreamUsage(eq(secondContext), eq(successResponse)))
                .thenReturn(usageSnapshot);
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(375);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(successResponse);
        verify(relayBillingService).reserve(firstContext);
        verify(relayBillingService, never()).reserve(secondContext);
        verify(relayBillingService).settle(billingSession, usageSnapshot);
        verify(relayPostActionService).aggregateSettledQuotaData(secondContext, usageSnapshot, 375);
        verify(relayUsageAccountingService).recordSettledUsage(secondContext, 375);
        verify(relayBillingService, never()).refund(billingSession);
    }

    @Test
    void relayChatCompletionAdvancesAutoGroupRetryIndexWhenCrossGroupRetryDisabled() {
        TokenContext tokenContext = new TokenContext(
                10,
                1,
                "token",
                1000,
                0,
                false,
                false,
                null,
                "default",
                "auto",
                false,
                null,
                -1L,
                false
        );
        ValidatedRelayChatRequest request = validatedRequest();
        BillingSession billingSession = mock(BillingSession.class);
        RelayHttpResponse retryableResponse = response(HttpStatus.SERVICE_UNAVAILABLE, "{}");
        RelayHttpResponse successResponse = response(HttpStatus.OK, "{\"usage\":{\"total_tokens\":140}}");
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 40, 140);
        java.util.List<Integer> observedGroupRetryIndexes = new java.util.ArrayList<>();

        when(relayContextFactory.build(
                eq(tokenContext),
                eq(request),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.<Integer>isNull(),
                org.mockito.ArgumentMatchers.any(com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState.class)
        )).thenAnswer(invocation -> {
            int retryIndex = invocation.getArgument(2);
            com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState state = invocation.getArgument(4);
            observedGroupRetryIndexes.add(state.getGroupRetryIndex());
            return relayContext(tokenContext, request, retryIndex, 100 + retryIndex);
        });
        when(relayBillingService.reserve(org.mockito.ArgumentMatchers.any(RelayContext.class))).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(org.mockito.ArgumentMatchers.any(RelayContext.class))).thenAnswer(invocation -> {
            RelayContext relayContext = invocation.getArgument(0);
            if (Integer.valueOf(100).equals(relayContext.getSelectedChannel().getId())) {
                return retryableResponse;
            }
            return successResponse;
        });
        when(relayPostActionService.resolveNonStreamUsage(
                org.mockito.ArgumentMatchers.any(RelayContext.class),
                eq(successResponse)
        )).thenReturn(usageSnapshot);
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(140);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(successResponse);
        assertThat(observedGroupRetryIndexes).containsExactly(0, 1);
    }
    @Test
    void relayChatCompletionUsesFallbackUsageForSettlementAndAccounting() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        RelayHttpResponse successResponse = response(HttpStatus.OK, "{\"choices\":[]}");
        RelayUsageSnapshot fallbackUsage = new RelayUsageSnapshot(100, 0, 100);

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(relayContext)).thenReturn(successResponse);
        when(relayPostActionService.resolveNonStreamUsage(relayContext, successResponse)).thenReturn(fallbackUsage);
        when(relayBillingService.settle(billingSession, fallbackUsage)).thenReturn(100);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(successResponse);
        verify(relayBillingService).settle(billingSession, fallbackUsage);
        verify(relayPostActionService).aggregateSettledQuotaData(relayContext, fallbackUsage, 100);
        verify(relayPostActionService).recordNonStreamResult(
                eq(relayContext), eq(successResponse), eq(fallbackUsage), anyLong());
        verify(relayUsageAccountingService).recordSettledUsage(relayContext, 100);
    }

    @Test
    void relayChatCompletionUsesProtocolSpecificNonStreamAdapter() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        RelayNonStreamUpstreamClient anthropicAdapter = mock(RelayNonStreamUpstreamClient.class);
        RelayHttpResponse successResponse = response(HttpStatus.OK, "{\"usage\":{\"input_tokens\":10}}");
        RelayUsageSnapshot fallbackUsage = new RelayUsageSnapshot(10, 0, 10);

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(anthropicAdapter.invoke(relayContext)).thenReturn(successResponse);
        when(relayPostActionService.resolveNonStreamUsage(relayContext, successResponse)).thenReturn(fallbackUsage);
        when(relayBillingService.settle(billingSession, fallbackUsage)).thenReturn(10);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request, anthropicAdapter);

        assertThat(actualResponse).isSameAs(successResponse);
        verify(anthropicAdapter).invoke(relayContext);
        verify(openAiCompatibleAdapter, never()).invoke(relayContext);
    }

    @Test
    void relayChatCompletionRefundsWhenFinalResponseIsNotSuccessful() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        RelayHttpResponse forbiddenResponse = response(HttpStatus.FORBIDDEN, "{\"error\":\"forbidden\"}");

        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES))
                .thenReturn(Optional.of("500-503"));

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(relayContext)).thenReturn(forbiddenResponse);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(forbiddenResponse);
        verify(relayBillingService).refund(billingSession);
        verify(relayBillingService, never()).settle(eq(billingSession), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void relayChatCompletionChargesViolationFeeWhenFinalResponseContainsViolationMarker() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        RelayHttpResponse violationResponse = response(
                HttpStatus.FORBIDDEN,
                "{\"error\":\"Content violates usage guidelines\"}"
        );

        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES))
                .thenReturn(Optional.of("500-503"));

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(relayContext)).thenReturn(violationResponse);

        RelayHttpResponse actualResponse = relayOrchestrator.relayChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(violationResponse);
        verify(relayBillingService).refund(billingSession);
        verify(relayViolationFeeService).chargeIfNeeded(relayContext, violationResponse);
    }

    @Test
    void relayChatCompletionRefundsWhenNonRetryableFailureHappens() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        BusinessException failure = new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to build relay upstream body");

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.invoke(relayContext)).thenThrow(failure);

        assertThatThrownBy(() -> relayOrchestrator.relayChatCompletion(tokenContext, request))
                .isSameAs(failure);
        verify(relayBillingService).refund(billingSession);
    }

    @Test
    void relayChatCompletionDoesNotRecordFailureWhenReserveFailsBeforeUpstreamCall() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BusinessException failure = new BusinessException(ErrorCode.FORBIDDEN, "User quota is not enough");

        when(relayContextFactory.build(tokenContext, request, 0, null)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenThrow(failure);

        assertThatThrownBy(() -> relayOrchestrator.relayChatCompletion(tokenContext, request))
                .isSameAs(failure);
        verify(relayPostActionService, never()).recordFailure(eq(relayContext), eq(failure), anyLong());
        verify(openAiCompatibleAdapter, never()).invoke(relayContext);
    }

    @Test
    void relayChatCompletionStopsBeforeRoutingWhenPrecheckFails() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedRequest();
        BusinessException failure = new BusinessException(ErrorCode.FORBIDDEN, "Request contains sensitive words");

        org.mockito.Mockito.doThrow(failure)
                .when(relayPrecheckService)
                .checkBeforeRelay(tokenContext, request);

        assertThatThrownBy(() -> relayOrchestrator.relayChatCompletion(tokenContext, request))
                .isSameAs(failure);
        verify(relayContextFactory, never()).build(tokenContext, request, 0, null);
        verify(relayBillingService, never()).reserve(org.mockito.ArgumentMatchers.any());
        verify(openAiCompatibleAdapter, never()).invoke(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void relayStreamChatCompletionReservesAndPassesBillingSessionToStreamService() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedStreamRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK,
                new HttpHeaders(),
                "{}",
                "upstream returned non-sse content-type for stream request",
                "upstream-request-id"
        );
        RelayStreamHttpResponse streamHttpResponse = mock(RelayStreamHttpResponse.class);

        when(relayContextFactory.build(tokenContext, request)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.openStream(relayContext)).thenReturn(upstreamResponse);
        when(relayStreamService.buildStreamResponse(
                eq(relayContext), eq(upstreamResponse), eq(billingSession), anyLong(), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(streamHttpResponse);

        RelayStreamHttpResponse actualResponse = relayOrchestrator.relayStreamChatCompletion(tokenContext, request);

        assertThat(actualResponse).isSameAs(streamHttpResponse);
        verify(relayBillingService).reserve(relayContext);
        verify(relayStreamService).buildStreamResponse(
                eq(relayContext), eq(upstreamResponse), eq(billingSession), anyLong(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void relayStreamChatCompletionRefundsWhenOpenStreamFails() {
        TokenContext tokenContext = tokenContext();
        ValidatedRelayChatRequest request = validatedStreamRequest();
        RelayContext relayContext = relayContext(tokenContext, request, 0, 100);
        BillingSession billingSession = mock(BillingSession.class);
        BusinessException failure = new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream stream request failed");

        when(relayContextFactory.build(tokenContext, request)).thenReturn(relayContext);
        when(relayBillingService.reserve(relayContext)).thenReturn(billingSession);
        when(openAiCompatibleAdapter.openStream(relayContext)).thenThrow(failure);

        assertThatThrownBy(() -> relayOrchestrator.relayStreamChatCompletion(tokenContext, request))
                .isSameAs(failure);
        verify(relayBillingService).refund(billingSession);
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "token", 1000, 0, false, false, null, "default", false, null, -1L, false);
    }

    private ValidatedRelayChatRequest validatedRequest() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setMaxTokens(256);
        return new ValidatedRelayChatRequest(request, null, new byte[0]);
    }

    private ValidatedRelayChatRequest validatedStreamRequest() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setMaxTokens(256);
        request.setStream(true);
        return new ValidatedRelayChatRequest(request, null, new byte[0]);
    }

    private RelayContext relayContext(TokenContext tokenContext,
                                      ValidatedRelayChatRequest request,
                                      int retryIndex,
                                      int channelId) {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(channelId);
        AbilityEntity abilityEntity = new AbilityEntity();
        return new RelayContext(
                tokenContext,
                request,
                "default",
                "gpt-4o",
                "gpt-4o",
                retryIndex,
                abilityEntity,
                channelEntity
        );
    }

    private RelayHttpResponse response(HttpStatus status, String body) {
        return new RelayHttpResponse(status, new HttpHeaders(), body, "upstream-request-id");
    }
}
