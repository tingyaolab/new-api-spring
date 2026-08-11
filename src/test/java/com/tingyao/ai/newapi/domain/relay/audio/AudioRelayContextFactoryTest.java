package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.domain.token.access.TokenModelAccessService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AudioRelayContextFactoryTest {

    @Test
    void usesResolvedAutoGroupFromSelectedRoute() {
        ChannelRoutingService routingService = mock(ChannelRoutingService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelRuntimeSnapshot route = new ChannelRuntimeSnapshot(12, 1, "audio", "",
                "tts-1", "premium", 0L, 1, null, null, null, null, null);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(12);
        channel.setType(1);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(routingService.selectRoute(any(TokenContext.class), any(ChannelRouteRequest.class))).thenReturn(route);
        when(channelRepository.mapEnabledChannelsByIds(List.of(12))).thenReturn(Map.of(12, channel));
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("key", 0, false));
        AudioRelayContextFactory factory = new AudioRelayContextFactory(routingService, channelRepository,
                userRepository, new ObjectMapper(), keyRuntimeService, new ChannelDefaultBaseUrlResolver(),
                new TokenModelAccessService(new ModelNameMatchingNormalizer()));

        AudioRelayContext context = factory.build(autoToken(),
                new ValidatedAudioRelayRequest(AudioRelayMode.SPEECH, "tts-1", "mp3"));

        assertThat(context.getEffectiveGroup()).isEqualTo("premium");
    }

    private TokenContext autoToken() {
        return new TokenContext(1, 2, "token", 1000, 0, false, false, null,
                "default", "auto", true, null, 0L, false);
    }
}
