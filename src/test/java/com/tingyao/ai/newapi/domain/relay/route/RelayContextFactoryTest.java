package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RelayContextFactoryTest {

    @Test
    void appliesDeepSeekDefaultBaseUrlForRelayWhenChannelUrlIsEmpty() {
        ChannelRoutingService channelRoutingService = mock(ChannelRoutingService.class);
        ChannelKeyRuntimeService channelKeyRuntimeService = mock(ChannelKeyRuntimeService.class);
        RelayRoutingPreparationService routingPreparationService = mock(RelayRoutingPreparationService.class);
        RelayContextFactory factory = new RelayContextFactory(
                channelRoutingService,
                new ChannelDefaultBaseUrlResolver(),
                channelKeyRuntimeService,
                routingPreparationService);
        ChannelRuntimeSnapshot selectedRoute = new ChannelRuntimeSnapshot(
                43, 43, "deepseek", "", "deepseek-v3", "default", 0L, 1,
                null, null, null, null, null);
        ChannelEntity selectedChannel = new ChannelEntity();
        selectedChannel.setId(43);
        selectedChannel.setType(43);
        selectedChannel.setBaseUrl("");

        when(routingPreparationService.prepare(any(), any(), any(), any(), any(), anyInt(), any()))
                .thenReturn(new RelayRoutePreparation("default", ChannelAffinityPreselectResult.empty(), null));
        when(channelRoutingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class), any()))
                .thenReturn(selectedRoute);
        when(routingPreparationService.loadSelectedChannel(selectedRoute)).thenReturn(selectedChannel);
        when(routingPreparationService.resolveUpstreamModel(selectedRoute, "deepseek-v3")).thenReturn("deepseek-v3");
        when(channelKeyRuntimeService.select(selectedChannel)).thenReturn(new ChannelKeySelection("sk-upstream", 0, false));

        RelayContext relayContext = factory.build(tokenContext(), validatedRequest());

        assertThat(relayContext.getSelectedChannel().getBaseUrl()).isEqualTo("https://api.deepseek.com");
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 1, "playground-default", 1000, 0,
                false, false, null, "default", "default", false, null, -1L, false);
    }

    private ValidatedRelayChatRequest validatedRequest() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("deepseek-v3");
        return new ValidatedRelayChatRequest(request, null, new byte[0], "/pg/chat/completions");
    }
}
