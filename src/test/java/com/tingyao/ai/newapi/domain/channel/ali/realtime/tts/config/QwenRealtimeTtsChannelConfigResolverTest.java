package com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config;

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

class QwenRealtimeTtsChannelConfigResolverTest {

    @Test
    void shouldResolveDashScopeEndpointAndSelectedKey() {
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(17);
        channel.setSettings("{\"qwen_realtime_tts\":{\"enabled\":true,\"workspace_id\":\"workspace-a\",\"voice\":\"Cherry\"}}");
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("dashscope-key", 1, true));
        QwenRealtimeTtsChannelConfigResolver resolver = new QwenRealtimeTtsChannelConfigResolver(new ObjectMapper(),
                keyRuntimeService);

        QwenRealtimeTtsChannelConfig config = resolver.resolve(routeContext(channel));

        assertThat(config.getEndpoint()).isEqualTo(
                "wss://dashscope.aliyuncs.com/api-ws/v1/realtime?model=qwen3-tts-flash-realtime");
        assertThat(config.getApiKey()).isEqualTo("dashscope-key");
        assertThat(config.getWorkspaceId()).isEqualTo("workspace-a");
        assertThat(config.getVoice()).isEqualTo("Cherry");
    }

    private RealtimeRouteContext routeContext(ChannelEntity channel) {
        TokenContext tokenContext = new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
        return new RealtimeRouteContext(tokenContext, "default", "qwen-tts", "qwen3-tts-flash-realtime", 0,
                null, channel, ChannelAffinityPreselectResult.empty());
    }
}
