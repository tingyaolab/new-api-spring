package com.tingyao.ai.newapi.domain.relay.realtime.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.google.tts.service.GoogleStreamingTtsSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.qwen.service.QwenRealtimeTtsSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RealtimeTtsSessionRouterTest {

    @Test
    void shouldRouteAliChannelToQwen() {
        RealtimeRouteContextFactory routeContextFactory = mock(RealtimeRouteContextFactory.class);
        GoogleStreamingTtsSessionOrchestrator googleOrchestrator = mock(GoogleStreamingTtsSessionOrchestrator.class);
        QwenRealtimeTtsSessionOrchestrator qwenOrchestrator = mock(QwenRealtimeTtsSessionOrchestrator.class);
        RealtimeTtsRelaySession expectedSession = mock(RealtimeTtsRelaySession.class);
        when(routeContextFactory.build(any(), any(), any(AutoGroupRetryState.class))).thenReturn(routeContext(17));
        when(qwenOrchestrator.open(any(), any(), any())).thenReturn(expectedSession);

        RealtimeTtsRelaySession actualSession = router(routeContextFactory, googleOrchestrator, qwenOrchestrator)
                .open(tokenContext(), routeRequest(), "session", mock(RealtimeTtsAudioListener.class));

        assertThat(actualSession).isSameAs(expectedSession);
        verify(qwenOrchestrator).open(any(), any(), any());
        verify(googleOrchestrator, never()).open(any(), any(), any());
    }

    @Test
    void shouldRouteNonAliChannelToGoogle() {
        RealtimeRouteContextFactory routeContextFactory = mock(RealtimeRouteContextFactory.class);
        GoogleStreamingTtsSessionOrchestrator googleOrchestrator = mock(GoogleStreamingTtsSessionOrchestrator.class);
        QwenRealtimeTtsSessionOrchestrator qwenOrchestrator = mock(QwenRealtimeTtsSessionOrchestrator.class);
        RealtimeTtsRelaySession expectedSession = mock(RealtimeTtsRelaySession.class);
        when(routeContextFactory.build(any(), any(), any(AutoGroupRetryState.class))).thenReturn(routeContext(41));
        when(googleOrchestrator.open(any(), any(), any())).thenReturn(expectedSession);

        RealtimeTtsRelaySession actualSession = router(routeContextFactory, googleOrchestrator, qwenOrchestrator)
                .open(tokenContext(), routeRequest(), "session", mock(RealtimeTtsAudioListener.class));

        assertThat(actualSession).isSameAs(expectedSession);
        verify(googleOrchestrator).open(any(), any(), any());
        verify(qwenOrchestrator, never()).open(any(), any(), any());
    }

    @Test
    void shouldRetryWithIncrementedRouteIndexBeforeOutput() {
        RealtimeRouteContextFactory routeContextFactory = mock(RealtimeRouteContextFactory.class);
        GoogleStreamingTtsSessionOrchestrator googleOrchestrator = mock(GoogleStreamingTtsSessionOrchestrator.class);
        QwenRealtimeTtsSessionOrchestrator qwenOrchestrator = mock(QwenRealtimeTtsSessionOrchestrator.class);
        RetryDecisionService retryDecisionService = new RetryDecisionService();
        RealtimeTtsRelaySession expectedSession = mock(RealtimeTtsRelaySession.class);
        when(routeContextFactory.build(any(), any(), any(AutoGroupRetryState.class))).thenReturn(routeContext(17));
        when(qwenOrchestrator.open(any(), any(), any()))
                .thenThrow(new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen upstream unavailable"))
                .thenReturn(expectedSession);
        RealtimeTtsSessionRouter router = new RealtimeTtsSessionRouter(routeContextFactory, googleOrchestrator,
                qwenOrchestrator, retryDecisionService);

        RealtimeTtsRelaySession actualSession = router.open(tokenContext(), routeRequest(), "session",
                mock(RealtimeTtsAudioListener.class));

        ArgumentCaptor<RealtimeRouteRequest> requestCaptor = ArgumentCaptor.forClass(RealtimeRouteRequest.class);
        verify(routeContextFactory, times(2)).build(
                any(), requestCaptor.capture(), any(AutoGroupRetryState.class));
        assertThat(requestCaptor.getAllValues().get(1).getRetryIndex()).isEqualTo(1);
        assertThat(actualSession).isSameAs(expectedSession);
    }

    private RealtimeTtsSessionRouter router(RealtimeRouteContextFactory routeContextFactory,
                                            GoogleStreamingTtsSessionOrchestrator googleOrchestrator,
                                            QwenRealtimeTtsSessionOrchestrator qwenOrchestrator) {
        RetryDecisionService retryDecisionService = new RetryDecisionService();
        return new RealtimeTtsSessionRouter(routeContextFactory, googleOrchestrator, qwenOrchestrator,
                retryDecisionService);
    }

    private RealtimeRouteContext routeContext(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(channelType);
        return new RealtimeRouteContext(tokenContext(), "default", "realtime-tts", "upstream-model", 0, null,
                channel, ChannelAffinityPreselectResult.empty());
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }

    private RealtimeRouteRequest routeRequest() {
        return new RealtimeRouteRequest("realtime-tts", "/v1/audio/speech/realtime", null,
                java.util.Map.of(), 0, null);
    }
}
