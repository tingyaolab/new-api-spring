package com.tingyao.ai.newapi.domain.relay.google.service;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.channel.google.realtime.config.GoogleStreamingAsrChannelConfig;
import com.tingyao.ai.newapi.domain.channel.google.realtime.config.GoogleStreamingAsrChannelConfigResolver;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrClient;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrSession;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GoogleStreamingAsrSessionOrchestratorTest {

    @Test
    void shouldRetrySynchronousConnectionFailureBeforeAudioIsSent() {
        RealtimeRouteContextFactory routeContextFactory = mock(RealtimeRouteContextFactory.class);
        GoogleStreamingAsrChannelConfigResolver configResolver = mock(GoogleStreamingAsrChannelConfigResolver.class);
        GoogleStreamingAsrClient googleStreamingAsrClient = mock(GoogleStreamingAsrClient.class);
        RealtimeBillingCoordinator billingCoordinator = mock(RealtimeBillingCoordinator.class);
        RetryDecisionService retryDecisionService = mock(RetryDecisionService.class);
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        GoogleStreamingAsrResponseMapper responseMapper = new GoogleStreamingAsrResponseMapper();
        GoogleStreamingAsrSessionOrchestrator orchestrator = new GoogleStreamingAsrSessionOrchestrator(
                routeContextFactory, configResolver, googleStreamingAsrClient, billingCoordinator,
                retryDecisionService, channelDisableTrigger, responseMapper);
        RealtimeRouteContext routeContext = routeContext();
        GoogleStreamingAsrChannelConfig config = new GoogleStreamingAsrChannelConfig(
                new GoogleGrpcCallConfig("speech.googleapis.com:443", "token", 30, true),
                new GoogleStreamingAsrStartRequest("projects/p/locations/global/recognizers/_", "chirp_3",
                        "zh-CN", 16000, true));
        RealtimeBillingSession firstBillingSession = mock(RealtimeBillingSession.class);
        RealtimeBillingSession secondBillingSession = mock(RealtimeBillingSession.class);
        GoogleStreamingAsrSession upstreamSession = mock(GoogleStreamingAsrSession.class);
        BusinessException upstreamFailure = new BusinessException(ErrorCode.BAD_GATEWAY, "Google upstream unavailable");
        when(routeContextFactory.build(any(), any())).thenReturn(routeContext);
        when(configResolver.resolve(any(), any(Integer.class), any(Boolean.class))).thenReturn(config);
        when(billingCoordinator.openSession(any(), any())).thenReturn(firstBillingSession, secondBillingSession);
        when(googleStreamingAsrClient.openSession(any(), any())).thenThrow(upstreamFailure).thenReturn(upstreamSession);
        when(retryDecisionService.shouldRetry(any(), any(), any(Boolean.class), any(Integer.class))).thenReturn(true);
        when(retryDecisionService.getMaxRetryTimes()).thenReturn(3);

        GoogleStreamingAsrRelaySession session = orchestrator.open(tokenContext(), routeRequest(), "session", 16000,
                true, mock(RealtimeAsrEventListener.class));

        ArgumentCaptor<RealtimeRouteRequest> routeCaptor = ArgumentCaptor.forClass(RealtimeRouteRequest.class);
        verify(routeContextFactory, times(2)).build(any(), routeCaptor.capture());
        assertThat(routeCaptor.getAllValues().get(1).getRetryIndex()).isEqualTo(1);
        verify(firstBillingSession).closeAndRefundPending();
        verify(channelDisableTrigger).triggerAsync(any(), any(Boolean.class), any(), any());
        verify(upstreamSession).start(config.getStartRequest());
        assertThat(session.canRetryBeforeMedia()).isTrue();
    }

    private RealtimeRouteContext routeContext() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(1);
        return new RealtimeRouteContext(tokenContext(), "default", "google-stt", "chirp_3", 0, null, channel,
                com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult.empty());
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }

    private RealtimeRouteRequest routeRequest() {
        return new RealtimeRouteRequest("google-stt", "/v1/realtime/stt", null, java.util.Map.of(), 0, null);
    }
}
