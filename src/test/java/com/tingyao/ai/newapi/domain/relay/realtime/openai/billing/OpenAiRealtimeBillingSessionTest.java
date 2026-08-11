package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OpenAiRealtimeBillingSessionTest {

    @Test
    void shouldIncrementallySettleResponseAndCloseOnlyOnce() {
        AudioRelayBillingService billingService = mock(AudioRelayBillingService.class);
        BillingSession billingSegment = mock(BillingSession.class);
        when(billingService.reserve(any(), any(), any(), any(), any())).thenReturn(billingSegment);
        when(billingService.settleRealtime(any(), any())).thenReturn(7);
        OpenAiRealtimeLogRecordService logRecordService = mock(OpenAiRealtimeLogRecordService.class);
        RelayUsageAccountingService accountingService = mock(RelayUsageAccountingService.class);
        OpenAiRealtimeBillingSession session = new OpenAiRealtimeBillingSession(
                "session", "request", routeContext(), billingService,
                new OpenAiRealtimeUsageAccumulator(new ObjectMapper()), logRecordService, accountingService);

        session.recordClientEvent("{\"type\":\"session.update\",\"session\":{\"instructions\":\"12345678\"}}");
        session.recordUpstreamEvent("{\"type\":\"response.done\"}");
        session.close("normal");
        session.close("duplicate");

        ArgumentCaptor<AudioRelayUsageSnapshot> usageCaptor = ArgumentCaptor.forClass(AudioRelayUsageSnapshot.class);
        verify(billingService).settleRealtime(any(), usageCaptor.capture());
        assertThat(usageCaptor.getValue().getInputTextTokens()).isEqualTo(2);
        verify(accountingService, times(1)).recordSettledUsage(any(RealtimeRouteContext.class), anyInt());
        verify(logRecordService, times(1)).record(any(), any(), any(), anyInt(), anyLong(), any());
    }

    @Test
    void shouldSettlePendingUsageWhenConnectionClosesBeforeResponseDone() {
        AudioRelayBillingService billingService = mock(AudioRelayBillingService.class);
        BillingSession billingSegment = mock(BillingSession.class);
        when(billingService.reserve(any(), any(), any(), any(), any())).thenReturn(billingSegment);
        when(billingService.settleRealtime(any(), any())).thenReturn(3);
        OpenAiRealtimeBillingSession session = new OpenAiRealtimeBillingSession(
                "session", "request", routeContext(), billingService,
                new OpenAiRealtimeUsageAccumulator(new ObjectMapper()),
                mock(OpenAiRealtimeLogRecordService.class), mock(RelayUsageAccountingService.class));

        session.recordClientEvent("{\"type\":\"session.update\",\"session\":{\"instructions\":\"pending\"}}");
        session.close("client_closed");

        verify(billingService).settleRealtime(any(), any(AudioRelayUsageSnapshot.class));
    }

    private RealtimeRouteContext routeContext() {
        TokenContext tokenContext = new TokenContext(1, 2, "token", 100, 0, false,
                false, "", "default", false, null, -1L, false);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(3);
        channel.setType(1);
        return new RealtimeRouteContext(tokenContext, "default", "gpt-realtime", "gpt-realtime",
                0, null, channel, ChannelAffinityPreselectResult.empty());
    }
}
