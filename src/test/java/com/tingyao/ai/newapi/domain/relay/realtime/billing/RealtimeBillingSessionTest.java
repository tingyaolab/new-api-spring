package com.tingyao.ai.newapi.domain.relay.realtime.billing;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RealtimeBillingSessionTest {

    @Test
    void shouldSettleSentSegmentAndRefundOnlyPendingSegmentsOnClose() {
        AudioRelayBillingService audioRelayBillingService = mock(AudioRelayBillingService.class);
        BillingSession firstBillingSession = mock(BillingSession.class);
        BillingSession secondBillingSession = mock(BillingSession.class);
        when(audioRelayBillingService.reserve(any(), any(), any(), any(), any()))
                .thenReturn(firstBillingSession, secondBillingSession);
        when(audioRelayBillingService.settleRealtime(eq(firstBillingSession), any(AudioRelayUsageSnapshot.class)))
                .thenReturn(123);
        RealtimeBillingSession billingSession = new RealtimeBillingSession("session-1", routeContext(),
                audioRelayBillingService, new RealtimeAudioTokenEstimator());

        RealtimeBillingSegment sentSegment = billingSession.reserveInputAudio(32000, 16000, 1);
        RealtimeBillingSegment pendingSegment = billingSession.reserveInputAudio(32000, 16000, 1);
        int quota = billingSession.settleSentInputAudio(sentSegment.getSequence());
        int refundedCount = billingSession.closeAndRefundPending();

        assertThat(quota).isEqualTo(123);
        assertThat(sentSegment.getInputAudioTokens()).isEqualTo(17);
        assertThat(sentSegment.isSettled()).isTrue();
        assertThat(pendingSegment.isRefunded()).isTrue();
        assertThat(refundedCount).isEqualTo(1);
        verify(audioRelayBillingService).settleRealtime(eq(firstBillingSession), any(AudioRelayUsageSnapshot.class));
        verify(audioRelayBillingService).refund(secondBillingSession);
        verify(audioRelayBillingService, times(0)).refund(firstBillingSession);
    }

    @Test
    void shouldRefundUnsentSegmentAndRejectRepeatedSettlement() {
        AudioRelayBillingService audioRelayBillingService = mock(AudioRelayBillingService.class);
        BillingSession reservedSession = mock(BillingSession.class);
        when(audioRelayBillingService.reserve(any(), any(), any(), any(), any())).thenReturn(reservedSession);
        RealtimeBillingSession billingSession = new RealtimeBillingSession("session-2", routeContext(),
                audioRelayBillingService, new RealtimeAudioTokenEstimator());

        RealtimeBillingSegment segment = billingSession.reserveInputAudio(32000, 16000, 1);
        billingSession.refundUnsentInputAudio(segment.getSequence());

        assertThatThrownBy(() -> billingSession.settleSentInputAudio(segment.getSequence()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Realtime billing segment is not pending");
        verify(audioRelayBillingService).refund(reservedSession);
    }

    @Test
    void shouldSettleDeliveredOutputAudioByPcmDuration() {
        AudioRelayBillingService audioRelayBillingService = mock(AudioRelayBillingService.class);
        BillingSession reservedSession = mock(BillingSession.class);
        when(audioRelayBillingService.reserve(any(), any(), any(), any(), any())).thenReturn(reservedSession);
        when(audioRelayBillingService.settleRealtime(eq(reservedSession), any(AudioRelayUsageSnapshot.class)))
                .thenReturn(456);
        RealtimeBillingSession billingSession = new RealtimeBillingSession("session-3", routeContext(),
                audioRelayBillingService, new RealtimeAudioTokenEstimator());

        RealtimeBillingSegment segment = billingSession.reserveOutputAudio(48_000, 24_000, 1);
        int quota = billingSession.settleDeliveredOutputAudio(segment.getSequence());

        assertThat(segment.getOutputAudioTokens()).isEqualTo(17);
        assertThat(quota).isEqualTo(456);
        assertThat(segment.isSettled()).isTrue();
        verify(audioRelayBillingService).settleRealtime(eq(reservedSession), any(AudioRelayUsageSnapshot.class));
    }

    @Test
    void shouldSettleDeliveredOutputAudioByReportedUsage() {
        AudioRelayBillingService audioRelayBillingService = mock(AudioRelayBillingService.class);
        BillingSession reservedSession = mock(BillingSession.class);
        when(audioRelayBillingService.reserve(any(), any(), any(), any(), any())).thenReturn(reservedSession);
        when(audioRelayBillingService.settleRealtime(eq(reservedSession), any(AudioRelayUsageSnapshot.class)))
                .thenReturn(100);
        RealtimeBillingSession billingSession = new RealtimeBillingSession("session-4", routeContext(),
                audioRelayBillingService, new RealtimeAudioTokenEstimator());

        RealtimeBillingSegment segment = billingSession.reserveOutputAudioTokens(50);
        billingSession.settleDeliveredOutputAudio(segment.getSequence(), 40);

        org.mockito.ArgumentCaptor<AudioRelayUsageSnapshot> usageCaptor =
                org.mockito.ArgumentCaptor.forClass(AudioRelayUsageSnapshot.class);
        verify(audioRelayBillingService).settleRealtime(eq(reservedSession), usageCaptor.capture());
        assertThat(usageCaptor.getValue().getOutputAudioTokens()).isEqualTo(40);
    }

    @Test
    void shouldEstimateQwenTtsOutputByOfficialAudioRule() {
        RealtimeAudioTokenEstimator estimator = new RealtimeAudioTokenEstimator();

        assertThat(estimator.estimateQwenTtsOutputAudioTokens(48_000, 24_000, 1)).isEqualTo(50);
        assertThat(estimator.estimateQwenTtsOutputAudioTokens(48_001, 24_000, 1)).isEqualTo(100);
    }

    private RealtimeRouteContext routeContext() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(1);
        return new RealtimeRouteContext(
                new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                        null, 0L, false),
                "default", "google-stt", "chirp_3", 0, new AbilityEntity(), channel,
                ChannelAffinityPreselectResult.empty());
    }
}
