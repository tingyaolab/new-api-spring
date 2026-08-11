package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class OpenAiChatToAnthropicResponseConverterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void convertsOpenAiToolCallAndUsageToClaudeMessage() throws Exception {
        OpenAiChatToAnthropicResponseConverter converter = new OpenAiChatToAnthropicResponseConverter(
                objectMapper, new OpenAiChatToAnthropicUsageConverter(objectMapper));
        RelayHttpResponse convertedResponse = converter.convert(new RelayHttpResponse(
                HttpStatus.OK,
                new HttpHeaders(),
                "{\"id\":\"chatcmpl_1\",\"model\":\"gpt-4o\",\"choices\":[{"
                        + "\"finish_reason\":\"tool_calls\",\"message\":{\"content\":\"I will check.\","
                        + "\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\",\"function\":{"
                        + "\"name\":\"weather\",\"arguments\":\"{\\\"city\\\":\\\"Shanghai\\\"}\"}}]}}],"
                        + "\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":20,\"prompt_tokens_details\":{"
                        + "\"cached_tokens\":30,\"cache_write_tokens\":50},\"cache_creation_input_tokens_1h\":20}}",
                "upstream-1"
        ));

        JsonNode response = objectMapper.readTree(convertedResponse.getBody());

        assertThat(response.path("type").asText()).isEqualTo("message");
        assertThat(response.path("stop_reason").asText()).isEqualTo("tool_use");
        assertThat(response.path("content")).hasSize(2);
        assertThat(response.path("content").get(1).path("type").asText()).isEqualTo("tool_use");
        assertThat(response.path("content").get(1).path("input").path("city").asText()).isEqualTo("Shanghai");
        assertThat(response.path("usage").path("input_tokens").asInt()).isEqualTo(20);
        assertThat(response.path("usage").path("cache_creation_input_tokens").asInt()).isEqualTo(50);
        assertThat(response.path("usage").path("cache_creation").path("ephemeral_5m_input_tokens").asInt()).isEqualTo(30);
        assertThat(response.path("usage").path("cache_creation").path("ephemeral_1h_input_tokens").asInt()).isEqualTo(20);
        assertThat(convertedResponse.getUsageBody()).contains("\"prompt_tokens\":100");
        assertThat(convertedResponse.getUpstreamRequestId()).isEqualTo("upstream-1");
    }
}
