package com.tingyao.ai.newapi.domain.relay.qwen.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeTtsSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeAudioTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSegment;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

class QwenRealtimeTtsRelaySessionTest {

    @Test
    void shouldSettleQwenOutputByTerminalAudioUsageAfterDelivery() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        RealtimeBillingSegment segment = mock(RealtimeBillingSegment.class);
        byte[] audioBytes = new byte[48_000];
        when(tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length, 24_000, 1)).thenReturn(50);
        when(billingSession.reserveOutputAudioTokens(50)).thenReturn(segment);
        when(segment.getSequence()).thenReturn(1L);
        when(segment.getOutputAudioTokens()).thenReturn(50);

        QwenRealtimeTtsRelaySession relaySession = createRelay(billingSession, tokenEstimator, downstreamListener);
        relaySession.attachUpstreamSession(mock(QwenRealtimeTtsSession.class));

        relaySession.onAudioChunk(audioBytes);
        relaySession.onOutputAudioTokensReported(40);
        relaySession.onCompleted();

        verify(downstreamListener).onAudioChunk(audioBytes);
        verify(downstreamListener).onCompleted();
        verify(billingSession).settleDeliveredOutputAudio(1L, 40);
        verify(billingSession, never()).refundUndeliveredOutputAudio(any(Long.class));
        verify(tokenEstimator).estimateQwenTtsOutputAudioTokens(48_000, 24_000, 1);
    }

    @Test
    void shouldRefundQwenOutputWhenDownstreamDeliveryFails() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        RealtimeBillingSegment segment = mock(RealtimeBillingSegment.class);
        byte[] audioBytes = new byte[48_000];
        BusinessException deliveryFailure = new BusinessException(ErrorCode.BAD_GATEWAY, "WebSocket write failed");
        when(tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length, 24_000, 1)).thenReturn(50);
        when(billingSession.reserveOutputAudioTokens(50)).thenReturn(segment);
        when(segment.getSequence()).thenReturn(2L);
        org.mockito.Mockito.doThrow(deliveryFailure).when(downstreamListener).onAudioChunk(audioBytes);

        QwenRealtimeTtsRelaySession relaySession = createRelay(billingSession, tokenEstimator, downstreamListener);
        relaySession.attachUpstreamSession(mock(QwenRealtimeTtsSession.class));

        assertThatThrownBy(() -> relaySession.onAudioChunk(audioBytes)).isSameAs(deliveryFailure);

        verify(billingSession).refundUndeliveredOutputAudio(2L);
        verify(billingSession, never()).settleDeliveredOutputAudio(any(Long.class));
    }

    @Test
    void shouldSettleMultipleChunksByTerminalUsageAndFallbackToEstimate() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        RealtimeBillingSegment firstSegment = outputSegment(1L, 50);
        RealtimeBillingSegment secondSegment = outputSegment(2L, 50);
        byte[] audioBytes = new byte[48_000];
        when(tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length, 24_000, 1)).thenReturn(50);
        when(billingSession.reserveOutputAudioTokens(50)).thenReturn(firstSegment, secondSegment);

        QwenRealtimeTtsRelaySession relaySession = createRelay(billingSession, tokenEstimator, downstreamListener);
        relaySession.attachUpstreamSession(mock(QwenRealtimeTtsSession.class));
        relaySession.onAudioChunk(audioBytes);
        relaySession.onAudioChunk(audioBytes);
        relaySession.onOutputAudioTokensReported(70);
        relaySession.onCompleted();

        verify(billingSession).settleDeliveredOutputAudio(1L, 50);
        verify(billingSession).settleDeliveredOutputAudio(2L, 20);
    }

    @Test
    void shouldSettleDeliveredChunksByEstimateWhenUsageIsMissing() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        RealtimeBillingSegment segment = outputSegment(1L, 50);
        byte[] audioBytes = new byte[48_000];
        when(tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length, 24_000, 1)).thenReturn(50);
        when(billingSession.reserveOutputAudioTokens(50)).thenReturn(segment);

        QwenRealtimeTtsRelaySession relaySession = createRelay(billingSession, tokenEstimator, downstreamListener);
        relaySession.attachUpstreamSession(mock(QwenRealtimeTtsSession.class));
        relaySession.onAudioChunk(audioBytes);
        relaySession.onCompleted();

        verify(billingSession).settleDeliveredOutputAudio(1L, 50);
    }

    @Test
    void shouldRefundDeliveredButUnsettledOutputWhenCallerClosesSession() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        QwenRealtimeTtsSession upstreamSession = mock(QwenRealtimeTtsSession.class);
        RealtimeBillingSegment segment = outputSegment(1L, 50);
        byte[] audioBytes = new byte[48_000];
        when(tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length, 24_000, 1)).thenReturn(50);
        when(billingSession.reserveOutputAudioTokens(50)).thenReturn(segment);

        QwenRealtimeTtsRelaySession relaySession = createRelay(billingSession, tokenEstimator, downstreamListener);
        relaySession.attachUpstreamSession(upstreamSession);
        relaySession.onAudioChunk(audioBytes);
        relaySession.close();

        verify(upstreamSession).close();
        verify(billingSession).closeAndRefundPending();
        verify(billingSession, never()).settleDeliveredOutputAudio(anyLong(), anyInt());
    }

    @Test
    void shouldNotifyDownstreamAndDisableChannelWhenUpstreamFails() {
        RealtimeBillingSession billingSession = mock(RealtimeBillingSession.class);
        RealtimeAudioTokenEstimator tokenEstimator = mock(RealtimeAudioTokenEstimator.class);
        RealtimeTtsAudioListener downstreamListener = mock(RealtimeTtsAudioListener.class);
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        IllegalStateException upstreamFailure = new IllegalStateException("upstream failed");
        QwenRealtimeTtsRelaySession relaySession = new QwenRealtimeTtsRelaySession(routeContext(), billingSession,
                tokenEstimator, downstreamListener, channelDisableTrigger);

        relaySession.onError(upstreamFailure);

        verify(downstreamListener).onError(upstreamFailure);
        verify(channelDisableTrigger).triggerAsync(any(), eq(false), eq(null), any());
    }

    private RealtimeBillingSegment outputSegment(long sequence, int outputAudioTokens) {
        RealtimeBillingSegment segment = mock(RealtimeBillingSegment.class);
        when(segment.getSequence()).thenReturn(sequence);
        when(segment.getOutputAudioTokens()).thenReturn(outputAudioTokens);
        return segment;
    }

    private QwenRealtimeTtsRelaySession createRelay(RealtimeBillingSession billingSession,
                                                     RealtimeAudioTokenEstimator tokenEstimator,
                                                     RealtimeTtsAudioListener downstreamListener) {
        return new QwenRealtimeTtsRelaySession(routeContext(), billingSession, tokenEstimator, downstreamListener,
                mock(ChannelDisableTrigger.class));
    }

    private RealtimeRouteContext routeContext() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(17);
        TokenContext tokenContext = new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default",
                false, null, 0L, false);
        return new RealtimeRouteContext(tokenContext, "default", "qwen-tts", "qwen3-tts-flash-realtime", 0,
                null, channel, ChannelAffinityPreselectResult.empty());
    }
}
