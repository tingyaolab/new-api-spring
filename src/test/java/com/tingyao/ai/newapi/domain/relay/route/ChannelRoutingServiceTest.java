package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelCache;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChannelRoutingServiceTest {

    private final ChannelCache channelCache = mock(ChannelCache.class);
    private final ChannelSelectionPolicy selectionPolicy = mock(ChannelSelectionPolicy.class);
    private final AutoGroupResolver autoGroupResolver = mock(AutoGroupResolver.class);
    private final ChannelRepository channelRepository = mock(ChannelRepository.class);
    private final ChannelRoutingService routingService = new ChannelRoutingService(
            channelCache, selectionPolicy, autoGroupResolver, channelRepository);

    @Test
    void shouldLoadSpecifiedChannelWithoutAbilityOrProtocolFiltering() {
        ChannelEntity channel = specifiedChannel(ChannelConstants.STATUS_ENABLED);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));

        ChannelRuntimeSnapshot selectedRoute = routingService.selectRoute(
                autoToken(), new ChannelRouteRequest("restricted", "unlisted-model", 4, 88, 41));

        assertThat(selectedRoute.getId()).isEqualTo(88);
        assertThat(selectedRoute.getType()).isEqualTo(ChannelConstants.TYPE_OPENAI);
        assertThat(selectedRoute.getGroup()).isEqualTo("restricted");
        assertThat(selectedRoute.getModel()).isEqualTo("unlisted-model");
        verify(channelRepository).findById(88);
        verifyNoInteractions(channelCache, selectionPolicy, autoGroupResolver);
    }

    @Test
    void shouldDistinguishMissingAndDisabledSpecifiedChannel() {
        when(channelRepository.findById(88)).thenReturn(Optional.empty());
        ChannelRouteRequest request = new ChannelRouteRequest("default", "gpt-4o", 0, 88, null);

        assertThatThrownBy(() -> routingService.selectRoute(autoToken(), request))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_INVALID_CHANNEL_ID);

        when(channelRepository.findById(88)).thenReturn(Optional.of(
                specifiedChannel(ChannelConstants.STATUS_MANUAL_DISABLED)));
        assertThatThrownBy(() -> routingService.selectRoute(autoToken(), request))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_CHANNEL_DISABLED);
    }

    @Test
    void shouldContinueToNextAutoGroupWhenFirstGroupHasNoChannel() {
        ChannelRuntimeSnapshot premiumRoute = snapshot(2, 17, "premium");
        when(autoGroupResolver.resolveForUser("default")).thenReturn(List.of("standard", "premium"));
        when(channelCache.getCandidates("standard", "qwen-tts")).thenReturn(List.of());
        when(channelCache.getCandidates("premium", "qwen-tts")).thenReturn(List.of(premiumRoute));
        when(selectionPolicy.select(any(), any())).thenReturn(premiumRoute);

        ChannelRuntimeSnapshot selectedRoute = routingService.selectRoute(
                autoToken(), new ChannelRouteRequest("auto", "qwen-tts", 0, null, 17));

        assertThat(selectedRoute).isSameAs(premiumRoute);
    }

    @Test
    void shouldPassChannelTypeAndGroupRetryIndexToSelectionPolicy() {
        ChannelRuntimeSnapshot route = snapshot(3, 41, "standard");
        AutoGroupRetryState retryState = new AutoGroupRetryState();
        retryState.increaseGroupRetry();
        retryState.increaseGroupRetry();
        when(autoGroupResolver.resolveForUser("default")).thenReturn(List.of("standard"));
        when(channelCache.getCandidates("standard", "google-stt")).thenReturn(List.of(route));
        when(selectionPolicy.select(any(), any())).thenReturn(route);

        routingService.selectRoute(autoToken(),
                new ChannelRouteRequest("auto", "google-stt", 9, null, 41), retryState);

        ArgumentCaptor<ChannelRouteRequest> requestCaptor = ArgumentCaptor.forClass(ChannelRouteRequest.class);
        verify(selectionPolicy).select(any(), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getGroup()).isEqualTo("standard");
        assertThat(requestCaptor.getValue().getRetryIndex()).isEqualTo(2);
        assertThat(requestCaptor.getValue().getChannelType()).isEqualTo(41);
    }

    @Test
    void shouldFailWhenUserHasNoAvailableAutoGroup() {
        when(autoGroupResolver.resolveForUser("default")).thenReturn(List.of());

        assertThatThrownBy(() -> routingService.selectRoute(
                autoToken(), new ChannelRouteRequest("auto", "gpt-4o", 0, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    private TokenContext autoToken() {
        return new TokenContext(1, 2, "token", 1000, 0, false, false, null,
                "default", "auto", true, null, 0L, false);
    }

    private ChannelRuntimeSnapshot snapshot(int id, int type, String group) {
        return new ChannelRuntimeSnapshot(id, type, "channel-" + id, "", "model", group,
                0L, 1, null, null, null, null, null);
    }

    private ChannelEntity specifiedChannel(int status) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(88);
        channel.setType(ChannelConstants.TYPE_OPENAI);
        channel.setName("specified");
        channel.setBaseUrl("https://specified.example.com");
        channel.setStatus(status);
        channel.setPriority(100L);
        channel.setWeight(20);
        channel.setModelMapping("{\"unlisted-model\":\"upstream-model\"}");
        return channel;
    }
}
