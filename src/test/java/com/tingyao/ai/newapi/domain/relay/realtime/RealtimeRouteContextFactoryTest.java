package com.tingyao.ai.newapi.domain.relay.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutePreparation;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutingPreparationService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RealtimeRouteContextFactoryTest {

    @Test
    void shouldReusePreparedRouteForRealtimeSession() throws Exception {
        ChannelRoutingService channelRoutingService = mock(ChannelRoutingService.class);
        RelayRoutingPreparationService preparationService = mock(RelayRoutingPreparationService.class);
        RealtimeRouteContextFactory factory = new RealtimeRouteContextFactory(channelRoutingService, preparationService);
        TokenContext tokenContext = tokenContext();
        RealtimeRouteRequest request = new RealtimeRouteRequest("google-stt", "/v1/realtime/stt",
                new ObjectMapper().readTree("{\"language\":\"zh-CN\"}"), java.util.Map.of("User-Agent", "test"), 0, null);
        ChannelAffinityPreselectResult affinity = ChannelAffinityPreselectResult.of(
                null, "channel_affinity:rule:google-stt:session", 300, "realtime-session");
        RelayRoutePreparation preparation = new RelayRoutePreparation("default", affinity, 2001);
        ChannelRuntimeSnapshot selectedRoute = new ChannelRuntimeSnapshot(2001, 1, "google-stt", "", "google-stt",
                "default", 0L, 1, "{\"google-stt\":\"chirp_3\"}", "", "", "", "");
        ChannelEntity selectedChannel = new ChannelEntity();
        selectedChannel.setId(2001);
        AbilityEntity selectedAbility = new AbilityEntity();

        when(preparationService.prepare(any(), any(), any(), any(), any(), any(Integer.class), any()))
                .thenReturn(preparation);
        when(channelRoutingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class), isNull()))
                .thenReturn(selectedRoute);
        when(preparationService.resolveUpstreamModel(selectedRoute, "google-stt")).thenReturn("chirp_3");
        when(preparationService.toAbilityEntity(selectedRoute)).thenReturn(selectedAbility);
        when(preparationService.loadSelectedChannel(selectedRoute)).thenReturn(selectedChannel);

        RealtimeRouteContext context = factory.build(tokenContext, request);

        ArgumentCaptor<ChannelRouteRequest> routeCaptor = ArgumentCaptor.forClass(ChannelRouteRequest.class);
        verify(channelRoutingService).selectRoute(
                org.mockito.ArgumentMatchers.eq(tokenContext), routeCaptor.capture(), isNull());
        assertThat(routeCaptor.getValue().getGroup()).isEqualTo("default");
        assertThat(routeCaptor.getValue().getRequestedChannelId()).isEqualTo(2001);
        assertThat(context.getSelectedChannel()).isSameAs(selectedChannel);
        assertThat(context.getUpstreamModel()).isEqualTo("chirp_3");
        assertThat(context.getAffinityPreselect().getInitialSelectedChannelId()).isEqualTo(2001);
    }

    @Test
    void shouldExposeResolvedAutoGroupInRealtimeContext() throws Exception {
        ChannelRoutingService channelRoutingService = mock(ChannelRoutingService.class);
        RelayRoutingPreparationService preparationService = mock(RelayRoutingPreparationService.class);
        RealtimeRouteContextFactory factory = new RealtimeRouteContextFactory(channelRoutingService, preparationService);
        TokenContext tokenContext = new TokenContext(10, 20, "token", 1000, 0, false, false, "",
                "default", "auto", true, null, 0L, false);
        RealtimeRouteRequest request = new RealtimeRouteRequest("google-stt", "/v1/realtime/stt",
                new ObjectMapper().readTree("{\"language\":\"zh-CN\"}"), java.util.Map.of(), 0, null);
        RelayRoutePreparation preparation = new RelayRoutePreparation(
                "auto", ChannelAffinityPreselectResult.empty(), null);
        ChannelRuntimeSnapshot selectedRoute = new ChannelRuntimeSnapshot(2001, 1, "google-stt", "",
                "google-stt", "premium", 0L, 1, null, "", "", "", "");
        ChannelEntity selectedChannel = new ChannelEntity();
        selectedChannel.setId(2001);

        when(preparationService.prepare(any(), any(), any(), any(), any(), any(Integer.class), any()))
                .thenReturn(preparation);
        when(channelRoutingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class), any()))
                .thenReturn(selectedRoute);
        when(preparationService.resolveUpstreamModel(selectedRoute, "google-stt")).thenReturn("google-stt");
        when(preparationService.loadSelectedChannel(selectedRoute)).thenReturn(selectedChannel);

        RealtimeRouteContext context = factory.build(tokenContext, request, new AutoGroupRetryState());

        assertThat(context.getEffectiveGroup()).isEqualTo("premium");
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }
}
