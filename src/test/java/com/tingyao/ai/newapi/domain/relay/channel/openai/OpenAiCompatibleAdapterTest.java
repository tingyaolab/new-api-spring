package com.tingyao.ai.newapi.domain.relay.channel.openai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiRequestMode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.relay.channel.ali.AliDashScopeCompatibleSupport;
import com.tingyao.ai.newapi.domain.relay.channel.vertex.VertexOpenSourceAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import java.lang.reflect.Method;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenAiCompatibleAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void removesPlaygroundGroupBeforeBuildingUpstreamRequest() throws Exception {
        RelayContext relayContext = playgroundRelayContext();
        OpenAiCompatibleAdapter adapter = new OpenAiCompatibleAdapter(
                mock(WebClient.Builder.class),
                mock(HttpClient.class),
                objectMapper,
                mock(ChannelKeyCodec.class),
                new AliDashScopeCompatibleSupport(),
                mock(VertexAiSettingsResolver.class),
                mock(VertexOpenSourceAdapter.class),
                new ParamOverrideEngine(objectMapper),
                mock(HeaderOverrideEngine.class)
        );
        // 该私有方法承载 Playground 字段剔除与模型映射。
        Method method = OpenAiCompatibleAdapter.class.getDeclaredMethod("buildUpstreamBody", RelayContext.class);
        method.setAccessible(true);

        RelayOverrideResult result = (RelayOverrideResult) method.invoke(adapter, relayContext);

        assertThat(result.getRequestBody().has("group")).isFalse();
        assertThat(result.getRequestBody().path("model").asText()).isEqualTo("upstream-gpt-4o");
    }

    @Test
    void writesMappedStableModerationModelToUpstreamRequest() throws Exception {
        String requestBody = "{\"input\":\"hello\",\"model\":\"text-moderation-stable\"}";
        JsonNode rootNode = objectMapper.readTree(requestBody);
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("text-moderation-stable");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request, rootNode, requestBody.getBytes(StandardCharsets.UTF_8)
        ).withRequestPath("/v1/moderations");
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setParamOverride("{}");
        RelayContext relayContext = new RelayContext(
                new TokenContext(null, 7, "moderation-default", 1000, 0, false, false,
                        null, "default", "default", false, null, -1L, false),
                validatedRequest,
                "default",
                "text-moderation-stable",
                "upstream-moderation-stable",
                0,
                new AbilityEntity(),
                channelEntity,
                ChannelAffinityPreselectResult.empty()
        );
        OpenAiCompatibleAdapter adapter = new OpenAiCompatibleAdapter(
                mock(WebClient.Builder.class),
                mock(HttpClient.class),
                objectMapper,
                mock(ChannelKeyCodec.class),
                new AliDashScopeCompatibleSupport(),
                mock(VertexAiSettingsResolver.class),
                mock(VertexOpenSourceAdapter.class),
                new ParamOverrideEngine(objectMapper),
                mock(HeaderOverrideEngine.class)
        );
        Method method = OpenAiCompatibleAdapter.class.getDeclaredMethod("buildUpstreamBody", RelayContext.class);
        method.setAccessible(true);

        RelayOverrideResult result = (RelayOverrideResult) method.invoke(adapter, relayContext);

        assertThat(result.getRequestBody().path("model").asText()).isEqualTo("upstream-moderation-stable");
    }

    @Test
    void delegatesVertexOpenSourceChannelToDedicatedAdapter() throws Exception {
        RelayContext relayContext = playgroundRelayContext();
        // 渠道类型和模型模式共同决定是否进入 Vertex 专用适配器。
        VertexAiSettingsResolver settingsResolver = mock(VertexAiSettingsResolver.class);
        when(settingsResolver.isVertexChannel(relayContext.getSelectedChannel())).thenReturn(true);
        when(settingsResolver.resolveRequestMode("upstream-gpt-4o"))
                .thenReturn(VertexAiRequestMode.OPEN_SOURCE);
        // 专用适配器返回值应原样交给上层既有结算链。
        VertexOpenSourceAdapter vertexOpenSourceAdapter = mock(VertexOpenSourceAdapter.class);
        RelayHttpResponse expectedResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{}", "vertex-request");
        when(vertexOpenSourceAdapter.invoke(org.mockito.ArgumentMatchers.eq(relayContext), any()))
                .thenReturn(expectedResponse);
        OpenAiCompatibleAdapter adapter = new OpenAiCompatibleAdapter(
                mock(WebClient.Builder.class),
                mock(HttpClient.class),
                objectMapper,
                mock(ChannelKeyCodec.class),
                new AliDashScopeCompatibleSupport(),
                settingsResolver,
                vertexOpenSourceAdapter,
                new ParamOverrideEngine(objectMapper),
                mock(HeaderOverrideEngine.class)
        );

        // 调用普通 OpenAI 入口，验证其只承担分派职责。
        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(vertexOpenSourceAdapter).invoke(org.mockito.ArgumentMatchers.eq(relayContext), any());
    }

    @Test
    void delegatesVertexOpenSourceStreamToDedicatedAdapter() throws Exception {
        RelayContext relayContext = playgroundRelayContext();
        // 流式与非流式必须使用相同的 Vertex OpenSource 判定规则。
        VertexAiSettingsResolver settingsResolver = mock(VertexAiSettingsResolver.class);
        when(settingsResolver.isVertexChannel(relayContext.getSelectedChannel())).thenReturn(true);
        when(settingsResolver.resolveRequestMode("upstream-gpt-4o"))
                .thenReturn(VertexAiRequestMode.OPEN_SOURCE);
        VertexOpenSourceAdapter vertexOpenSourceAdapter = mock(VertexOpenSourceAdapter.class);
        RelayStreamUpstreamResponse expectedResponse = mock(RelayStreamUpstreamResponse.class);
        when(vertexOpenSourceAdapter.openStream(org.mockito.ArgumentMatchers.eq(relayContext), any()))
                .thenReturn(expectedResponse);
        OpenAiCompatibleAdapter adapter = new OpenAiCompatibleAdapter(
                mock(WebClient.Builder.class),
                mock(HttpClient.class),
                objectMapper,
                mock(ChannelKeyCodec.class),
                new AliDashScopeCompatibleSupport(),
                settingsResolver,
                vertexOpenSourceAdapter,
                new ParamOverrideEngine(objectMapper),
                mock(HeaderOverrideEngine.class)
        );

        // 流式请求也必须先经专用适配器完成 Vertex OAuth 鉴权。
        RelayStreamUpstreamResponse response = adapter.openStream(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(vertexOpenSourceAdapter).openStream(org.mockito.ArgumentMatchers.eq(relayContext), any());
    }

    private RelayContext playgroundRelayContext() throws Exception {
        // 构造包含 group 的 Playground 请求，覆盖既有本地字段清理逻辑。
        String requestBody = "{\"model\":\"gpt-4o\",\"group\":\"vip\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}";
        JsonNode rootNode = objectMapper.readTree(requestBody);
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setGroup("vip");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request,
                rootNode,
                requestBody.getBytes(StandardCharsets.UTF_8)
        // 与 controller 进入适配器前写入的请求路径保持一致。
        ).withRequestPath("/pg/chat/completions");
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setParamOverride("{}");
        return new RelayContext(
                new TokenContext(null, 7, "playground-vip", 1000, 0, false, false,
                        null, "default", "vip", false, null, -1L, false),
                validatedRequest,
                "vip",
                "gpt-4o",
                "upstream-gpt-4o",
                0,
                new AbilityEntity(),
                channelEntity,
                ChannelAffinityPreselectResult.empty()
        );
    }
}
