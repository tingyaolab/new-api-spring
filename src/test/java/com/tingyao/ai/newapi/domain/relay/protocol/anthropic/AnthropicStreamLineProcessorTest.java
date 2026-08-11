package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicStreamLineProcessorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void mergesClaudeUsageAndPatchesMessageDeltaEvent() throws Exception {
        AnthropicStreamLineProcessor processor = new AnthropicStreamLineProcessor(objectMapper);

        RelayStreamProcessedLine messageStart = processor.process("data: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":12,\"cache_read_input_tokens\":3,\"cache_creation\":{\"ephemeral_5m_input_tokens\":4}}}}");
        RelayStreamProcessedLine messageDelta = processor.process("data: {\"type\":\"message_delta\",\"usage\":{\"output_tokens\":7}}");

        assertThat(messageStart.getResponseContent()).startsWith("event: message_start\ndata: ");
        assertThat(messageStart.getUsageSnapshot().getPromptTokens()).isEqualTo(12);
        assertThat(messageStart.getUsageSnapshot().getCachedTokens()).isEqualTo(3);
        assertThat(messageStart.getUsageSnapshot().getCacheCreationTokens()).isEqualTo(4);

        assertThat(messageDelta.getResponseContent()).startsWith("event: message_delta\ndata: ");
        assertThat(messageDelta.getUsageSnapshot().getCompletionTokens()).isEqualTo(7);
        assertThat(messageDelta.getUsageSnapshot().getTotalTokens()).isEqualTo(19);
        assertThat(messageDelta.getUsageSnapshot().getUsageSemantic()).isEqualTo("anthropic");

        JsonNode responseEvent = objectMapper.readTree(extractPayload(messageDelta.getResponseContent()));
        assertThat(responseEvent.path("usage").path("input_tokens").asInt()).isEqualTo(12);
        assertThat(responseEvent.path("usage").path("cache_read_input_tokens").asInt()).isEqualTo(3);
        assertThat(responseEvent.path("usage").path("cache_creation_input_tokens").asInt()).isEqualTo(4);
        assertThat(responseEvent.path("usage").path("cache_creation")
                .path("ephemeral_5m_input_tokens").asInt()).isEqualTo(4);
    }

    @Test
    void suppressesUpstreamEventAndBlankLines() {
        AnthropicStreamLineProcessor processor = new AnthropicStreamLineProcessor(objectMapper);

        assertThat(processor.process("event: message_start").getResponseContent()).isNull();
        assertThat(processor.process("").getResponseContent()).isNull();
    }

    @Test
    void rejectsClaudeErrorEvent() {
        AnthropicStreamLineProcessor processor = new AnthropicStreamLineProcessor(objectMapper);

        assertThatThrownBy(() -> processor.process(
                "data: {\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"busy\"}}"))
                .hasMessage("Anthropic stream error: busy");
    }

    private String extractPayload(String responseContent) {
        int payloadStart = responseContent.indexOf("data: ") + "data: ".length();
        return responseContent.substring(payloadStart).trim();
    }
}
