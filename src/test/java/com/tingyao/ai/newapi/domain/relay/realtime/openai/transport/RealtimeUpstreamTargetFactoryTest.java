package com.tingyao.ai.newapi.domain.relay.realtime.openai.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.azure.config.AzureChannelProperties;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RealtimeUpstreamTargetFactoryTest {

    private ChannelKeyRuntimeService channelKeyRuntimeService;
    private RealtimeUpstreamTargetFactory targetFactory;

    @BeforeEach
    void setUp() {
        channelKeyRuntimeService = mock(ChannelKeyRuntimeService.class);
        targetFactory = new RealtimeUpstreamTargetFactory(
                new ChannelDefaultBaseUrlResolver(),
                channelKeyRuntimeService,
                new HeaderOverrideEngine(new ObjectMapper()),
                new AzureChannelProperties());
    }

    @Test
    void shouldBuildBearerTargetWithoutForwardingClientKey() {
        ChannelEntity channel = channel(1, "https://api.example.com", "org-example");
        when(channelKeyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("upstream-key", 0, false));

        RealtimeUpstreamTarget target = targetFactory.create(route(channel, "gpt-realtime", "mapped-model"),
                Map.of("x-trace-id", "trace", "authorization", "Bearer client-key"), false);

        assertThat(target.getUri().toString())
                .isEqualTo("wss://api.example.com/v1/realtime?model=gpt-realtime");
        assertThat(target.getHeaders())
                .containsEntry("authorization", "Bearer upstream-key")
                .containsEntry("openai-organization", "org-example")
                .doesNotContainValue("Bearer client-key");
        assertThat(target.getSubProtocols()).isEmpty();
    }

    @Test
    void shouldBuildGoCompatibleProtocolAuthenticationTarget() {
        ChannelEntity channel = channel(1, "https://api.example.com", null);
        when(channelKeyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("upstream-key", 0, false));

        RealtimeUpstreamTarget target = targetFactory.create(route(channel, "gpt-realtime", "mapped-model"),
                Map.of(), true);

        assertThat(target.getHeaders()).doesNotContainKeys("authorization", "api-key");
        assertThat(target.getSubProtocols()).containsExactly(
                "realtime", "openai-insecure-api-key.upstream-key", "openai-beta.realtime-v1");
    }

    @Test
    void shouldBuildAzureTargetWithMappedDeployment() {
        ChannelEntity channel = channel(3, "https://resource.openai.azure.com", null);
        when(channelKeyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("azure-key", 0, false));

        RealtimeUpstreamTarget target = targetFactory.create(route(channel, "public-model", "deployment-name"),
                Map.of(), true);

        assertThat(target.getUri().toString()).isEqualTo(
                "wss://resource.openai.azure.com/openai/realtime?deployment=deployment-name&api-version=2025-04-01-preview");
        assertThat(target.getHeaders()).containsEntry("api-key", "azure-key");
        assertThat(target.getSubProtocols()).isEmpty();
    }

    private ChannelEntity channel(int type, String baseUrl, String organization) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(10);
        channel.setType(type);
        channel.setBaseUrl(baseUrl);
        channel.setOpenaiOrganization(organization);
        return channel;
    }

    private RealtimeRouteContext route(ChannelEntity channel, String requestModel, String upstreamModel) {
        return new RealtimeRouteContext(null, "default", requestModel, upstreamModel, 0,
                null, channel, ChannelAffinityPreselectResult.empty());
    }
}
