package com.tingyao.ai.newapi.domain.task.routing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.token.access.TokenModelAccessService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaskRouteContextFactoryTest {

    @Test
    void selectsGeminiChannelAndMapsUpstreamModel() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(24, ChannelConstants.TYPE_GEMINI, "gemini", "",
                "veo-3.1-generate-preview", "default", 0L, 1,
                "{\"veo-3.1-generate-preview\":\"mapped-veo\"}", null, null, null, null);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(24);
        channel.setType(ChannelConstants.TYPE_GEMINI);
        when(routingService.selectRoute(org.mockito.ArgumentMatchers.any(TokenContext.class),
                org.mockito.ArgumentMatchers.any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(java.util.List.of(24))).thenReturn(Map.of(24, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("runtime-key", 0, false));
        TaskRouteContextFactory factory = factory(routingService, channelRepository, keyRuntimeService);

        TaskRouteContext context = factory.build(token("default", false, null), "veo-3.1-generate-preview", ChannelConstants.TYPE_GEMINI);

        ArgumentCaptor<ChannelRouteRequest> routeCaptor = ArgumentCaptor.forClass(ChannelRouteRequest.class);
        verify(routingService).selectRoute(org.mockito.ArgumentMatchers.any(TokenContext.class), routeCaptor.capture());
        assertThat(routeCaptor.getValue().getChannelType()).isEqualTo(ChannelConstants.TYPE_GEMINI);
        assertThat(context.getEffectiveGroup()).isEqualTo("default");
        assertThat(context.getUpstreamModelName()).isEqualTo("mapped-veo");
        assertThat(context.getUsingKey()).isEqualTo("runtime-key");
        assertThat(channel.getBaseUrl()).isEqualTo("https://generativelanguage.googleapis.com");
    }

    @Test
    void rejectsModelOutsideTokenWhitelistBeforeRouting() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        TaskRouteContextFactory factory = factory(routingService, mock(ChannelRepository.class), mock(ChannelKeyRuntimeService.class));

        assertThatThrownBy(() -> factory.build(token("default", true, "allowed-model"), "blocked-model", ChannelConstants.TYPE_GEMINI))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_TOKEN_MODEL_FORBIDDEN);
        verifyNoInteractions(routingService);
    }

    @Test
    void usesResolvedAutoGroupFromSelectedRoute() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(24, ChannelConstants.TYPE_GEMINI, "gemini", "",
                "veo-model", "premium", 0L, 1, null, null, null, null, null);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(24);
        channel.setType(ChannelConstants.TYPE_GEMINI);
        when(routingService.selectRoute(org.mockito.ArgumentMatchers.any(TokenContext.class),
                org.mockito.ArgumentMatchers.any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(java.util.List.of(24))).thenReturn(Map.of(24, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("runtime-key", 0, false));

        TaskRouteContext context = factory(routingService, channelRepository, keyRuntimeService)
                .build(token("auto", false, null), "veo-model", ChannelConstants.TYPE_GEMINI);

        assertThat(context.getEffectiveGroup()).isEqualTo("premium");
    }

    private TaskRouteContextFactory factory(ChannelRoutingService routingService,
                                            ChannelRepository channelRepository,
                                            ChannelKeyRuntimeService keyRuntimeService) {
        return new TaskRouteContextFactory(routingService, channelRepository, mock(UserRepository.class),
                keyRuntimeService, new ObjectMapper(),
                new TokenModelAccessService(new ModelNameMatchingNormalizer()));
    }

    private TokenContext token(String group, boolean modelLimitsEnabled, String modelLimits) {
        return new TokenContext(12, 7, "task-token", 1000, 0, false, modelLimitsEnabled, modelLimits,
                group, false, null, 0L, false);
    }
}
