package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnthropicToOpenAiChatRequestConverterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void convertsClaudeMessagesToolsAndImagesToOpenAiChat() throws Exception {
        AnthropicSettingsResolver settingsResolver = mock(AnthropicSettingsResolver.class);
        when(settingsResolver.resolveDefaultMaxTokens("claude-upstream")).thenReturn(2048);
        AnthropicToOpenAiChatRequestConverter converter = new AnthropicToOpenAiChatRequestConverter(
                objectMapper, settingsResolver);

        ObjectNode convertedRequest = converter.convert(relayContext("{"
                + "\"model\":\"claude-sonnet\",\"max_tokens\":0,\"temperature\":0.4,"
                + "\"top_p\":0.9,\"top_k\":40,\"stop_sequences\":[\"END\",\"STOP\"],"
                + "\"system\":[{\"type\":\"text\",\"text\":\"system-a\"},{\"type\":\"text\",\"text\":\"system-b\"}],"
                + "\"tools\":[{\"name\":\"weather\",\"description\":\"query weather\","
                + "\"input_schema\":{\"type\":\"object\"}}],"
                + "\"messages\":["
                + "{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"look\"},"
                + "{\"type\":\"image\",\"source\":{\"media_type\":\"image/png\",\"data\":\"abc\"}}]},"
                + "{\"role\":\"assistant\",\"content\":[{\"type\":\"tool_use\",\"id\":\"toolu_1\","
                + "\"name\":\"weather\",\"input\":{\"city\":\"Shanghai\"}}]},"
                + "{\"role\":\"user\",\"content\":[{\"type\":\"tool_result\",\"tool_use_id\":\"toolu_1\","
                + "\"content\":\"sunny\"}]}]}"));

        assertThat(convertedRequest.path("model").asText()).isEqualTo("claude-sonnet");
        assertThat(convertedRequest.path("max_tokens").asInt()).isEqualTo(2048);
        assertThat(convertedRequest.path("stop")).containsExactly(
                objectMapper.getNodeFactory().textNode("END"), objectMapper.getNodeFactory().textNode("STOP"));
        assertThat(convertedRequest.path("tools").get(0).path("function").path("parameters").path("type").asText())
                .isEqualTo("object");
        assertThat(convertedRequest.path("messages")).hasSize(4);
        assertThat(convertedRequest.path("messages").get(0).path("content").asText()).isEqualTo("system-asystem-b");
        assertThat(convertedRequest.path("messages").get(1).path("content").get(1).path("image_url").path("url").asText())
                .isEqualTo("data:image/png;base64,abc");
        assertThat(convertedRequest.path("messages").get(2).path("tool_calls").get(0).path("function").path("arguments").asText())
                .isEqualTo("{\"city\":\"Shanghai\"}");
        assertThat(convertedRequest.path("messages").get(3).path("role").asText()).isEqualTo("tool");
        assertThat(convertedRequest.path("messages").get(3).path("name").asText()).isEqualTo("weather");
        assertThat(convertedRequest.path("messages").get(3).path("content").asText()).isEqualTo("sunny");
    }

    private RelayContext relayContext(String requestBody) throws Exception {
        JsonNode rootNode = objectMapper.readTree(requestBody);
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("claude-sonnet");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request, rootNode, requestBody.getBytes(StandardCharsets.UTF_8));
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getValidatedRequest()).thenReturn(validatedRequest);
        when(relayContext.getUpstreamModel()).thenReturn("claude-upstream");
        return relayContext;
    }
}
