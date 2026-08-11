package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.domain.token.access.TokenModelAccessService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImageRelayContextFactoryTest {

    @Test
    void usesResolvedAutoGroupFromSelectedRoute() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(41, ChannelConstants.TYPE_VERTEX_AI,
                "vertex", "", "imagen-3.0-generate-001", "premium", 0L, 1,
                null, null, null, null, null);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(41);
        channel.setType(ChannelConstants.TYPE_VERTEX_AI);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(routingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(List.of(41))).thenReturn(Map.of(41, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("key", 0, false));
        ImageRelayContextFactory factory = new ImageRelayContextFactory(routingService, channelRepository,
                userRepository, new ObjectMapper(), keyRuntimeService, new ChannelDefaultBaseUrlResolver(),
                new TokenModelAccessService(new ModelNameMatchingNormalizer()));
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("imagen-3.0-generate-001");

        ImageRelayContext context = factory.build(autoToken(),
                new ValidatedImageRelayRequest(request, null, new byte[0]));

        assertThat(context.getEffectiveGroup()).isEqualTo("premium");
    }

    @Test
    void acceptsOpenAiGenerationAndAppliesModelMapping() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(
                1, ChannelConstants.TYPE_OPENAI, "openai", "", "gpt-image-1", "default", 0L, 1,
                "{\"gpt-image-1\":\"gpt-image-1-high\"}", null, null, null, null
        );
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setType(ChannelConstants.TYPE_OPENAI);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(routingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(List.of(1))).thenReturn(Map.of(1, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("openai-key", 0, false));
        ImageRelayContextFactory factory = new ImageRelayContextFactory(
                routingService, channelRepository, userRepository, new ObjectMapper(), keyRuntimeService,
                new ChannelDefaultBaseUrlResolver(), new TokenModelAccessService(new ModelNameMatchingNormalizer())
        );
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("gpt-image-1");

        ImageRelayContext context = factory.build(
                autoToken(), new ValidatedImageRelayRequest(request, new ObjectMapper().createObjectNode(), new byte[0])
        );

        assertThat(context.getUpstreamModel()).isEqualTo("gpt-image-1-high");
        assertThat(context.getSelectedChannel().getBaseUrl()).isEqualTo("https://api.openai.com");
    }

    @Test
    void acceptsAzureGenerationAndKeepsConfiguredEndpoint() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(
                3, ChannelConstants.TYPE_AZURE, "azure", "https://resource.openai.azure.com",
                "dall-e-3", "default", 0L, 1, null, null, null, null, null
        );
        ChannelEntity channel = new ChannelEntity();
        channel.setId(3);
        channel.setType(ChannelConstants.TYPE_AZURE);
        channel.setBaseUrl("https://resource.openai.azure.com");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(routingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(List.of(3))).thenReturn(Map.of(3, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("azure-key", 0, false));
        ImageRelayContextFactory factory = new ImageRelayContextFactory(
                routingService, channelRepository, userRepository, new ObjectMapper(), keyRuntimeService,
                new ChannelDefaultBaseUrlResolver(), new TokenModelAccessService(new ModelNameMatchingNormalizer())
        );
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("dall-e-3");

        ImageRelayContext context = factory.build(
                autoToken(), new ValidatedImageRelayRequest(request, new ObjectMapper().createObjectNode(), new byte[0])
        );

        assertThat(context.getSelectedChannel().getType()).isEqualTo(ChannelConstants.TYPE_AZURE);
        assertThat(context.getSelectedChannel().getBaseUrl()).isEqualTo("https://resource.openai.azure.com");
    }

    @Test
    void acceptsAliVolcEngineAndReplicateGenerationChannels() {
        int[] channelTypes = {
                ChannelConstants.TYPE_ALI,
                ChannelConstants.TYPE_VOLC_ENGINE,
                ChannelConstants.TYPE_REPLICATE
        };

        for (int channelType : channelTypes) {
            ImageRelayContext context = buildGenerationContext(channelType);
            assertThat(context.getSelectedChannel().getType()).isEqualTo(channelType);
            assertThat(context.getSelectedChannel().getBaseUrl()).isEqualTo("https://images.example.com");
        }
    }

    private ImageRelayContext buildGenerationContext(int channelType) {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        String model = switch (channelType) {
            case ChannelConstants.TYPE_ALI -> "qwen-image-plus";
            case ChannelConstants.TYPE_VOLC_ENGINE -> "doubao-seedream-4-0";
            case ChannelConstants.TYPE_REPLICATE -> "black-forest-labs/flux-1.1-pro";
            default -> "gpt-image-1";
        };
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(
                channelType, channelType, "image", "https://images.example.com",
                model, "default", 0L, 1, null, null, null, null, null
        );
        ChannelEntity channel = new ChannelEntity();
        channel.setId(channelType);
        channel.setType(channelType);
        channel.setBaseUrl("https://images.example.com");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(routingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(List.of(channelType)))
                .thenReturn(Map.of(channelType, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("image-key", 0, false));
        ImageRelayContextFactory factory = new ImageRelayContextFactory(
                routingService, channelRepository, userRepository, new ObjectMapper(), keyRuntimeService,
                new ChannelDefaultBaseUrlResolver(), new TokenModelAccessService(new ModelNameMatchingNormalizer())
        );
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel(model);

        return factory.build(
                autoToken(), new ValidatedImageRelayRequest(request, new ObjectMapper().createObjectNode(), new byte[0])
        );
    }

    private TokenContext autoToken() {
        return new TokenContext(1, 2, "token", 1000, 0, false, false, null,
                "default", "auto", true, null, 0L, false);
    }
}
