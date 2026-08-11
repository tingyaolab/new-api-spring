package com.tingyao.ai.newapi.domain.relay.channel.ali;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import static org.assertj.core.api.Assertions.assertThat;

class AliDashScopeCompatibleSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AliDashScopeCompatibleSupport support = new AliDashScopeCompatibleSupport();

    @Test
    void shouldResolveAliDefaultBaseUrl() {
        ChannelEntity channelEntity = aliChannel();

        String defaultBaseUrl = support.resolveDefaultBaseUrl(channelEntity);

        assertThat(defaultBaseUrl).isEqualTo("https://dashscope.aliyuncs.com");
    }

    @Test
    void shouldBuildChatAndCompletionsUrls() {
        RelayContext chatContext = relayContext("/v1/chat/completions", false);
        RelayContext completionsContext = relayContext("/v1/completions", false);

        assertThat(support.buildUpstreamUrl(chatContext))
                .isEqualTo("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions");
        assertThat(support.buildUpstreamUrl(completionsContext))
                .isEqualTo("https://dashscope.aliyuncs.com/compatible-mode/v1/completions");
    }

    @Test
    void shouldKeepCompletionsPathForOpenAiCompatibleChannel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(1);
        channel.setBaseUrl("https://api.example.com/");

        assertThat(support.buildUpstreamUrl(relayContext("/v1/completions", false, channel)))
                .isEqualTo("https://api.example.com/v1/completions");
    }

    @Test
    void shouldApplyStreamAndPluginHeaders() {
        HttpHeaders headers = new HttpHeaders();

        support.applyHeaders(headers, relayContext("/v1/chat/completions", true));

        assertThat(headers.getFirst("X-DashScope-SSE")).isEqualTo("enable");
        assertThat(headers.getFirst("X-DashScope-Plugin")).isEqualTo("plugin-name");
    }

    @Test
    void shouldClampTopPForAliRequest() {
        ObjectNode highTopPBody = objectMapper.createObjectNode();
        highTopPBody.put("top_p", 1D);
        ObjectNode lowTopPBody = objectMapper.createObjectNode();
        lowTopPBody.put("top_p", 0D);

        support.customizeRequestBody(relayContext("/v1/chat/completions", false), highTopPBody);
        support.customizeRequestBody(relayContext("/v1/chat/completions", false), lowTopPBody);

        assertThat(highTopPBody.get("top_p").asDouble()).isEqualTo(0.999D);
        assertThat(lowTopPBody.get("top_p").asDouble()).isEqualTo(0.001D);
    }

    private RelayContext relayContext(String requestPath, boolean stream) {
        return relayContext(requestPath, stream, aliChannel());
    }

    private RelayContext relayContext(String requestPath, boolean stream, ChannelEntity channel) {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("qwen-plus");
        request.setStream(stream);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request,
                objectMapper.createObjectNode(),
                new byte[0],
                requestPath
        );
        return new RelayContext(tokenContext(), validatedRequest, "default", "qwen-plus", "qwen-plus", 0, null, channel);
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 1, "token", 100, 0, false, false, null, "default", false, null, -1L, false);
    }

    private ChannelEntity aliChannel() {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setType(ChannelConstants.TYPE_ALI);
        channelEntity.setBaseUrl("https://dashscope.aliyuncs.com");
        channelEntity.setOther("plugin-name");
        return channelEntity;
    }
}
