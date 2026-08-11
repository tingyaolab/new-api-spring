package com.tingyao.ai.newapi.domain.channel.ali.realtime.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

class QwenRealtimeAsrChannelConfigResolverTest {

    @Test
    void shouldResolveWorkspaceEndpointAndSelectedMultiKey() {
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(17);
        channel.setSettings("{\"qwen_realtime_asr\":{\"enabled\":true,\"workspace_id\":\"workspace-a\"}}");
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("dashscope-key", 1, true));
        QwenRealtimeAsrChannelConfigResolver resolver = new QwenRealtimeAsrChannelConfigResolver(new ObjectMapper(),
                keyRuntimeService);
        RealtimeRouteContext routeContext = new RealtimeRouteContext(tokenContext(), "default", "qwen-asr",
                "qwen3-asr-flash-realtime", 0, null, channel, ChannelAffinityPreselectResult.empty());

        QwenRealtimeAsrChannelConfig config = resolver.resolve(routeContext, "zh");

        assertThat(config.getEndpoint()).isEqualTo(
                "wss://workspace-a.cn-beijing.maas.aliyuncs.com/api-ws/v1/realtime?model=qwen3-asr-flash-realtime");
        assertThat(config.getApiKey()).isEqualTo("dashscope-key");
        assertThat(config.getLanguage()).isEqualTo("zh");
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }
}
