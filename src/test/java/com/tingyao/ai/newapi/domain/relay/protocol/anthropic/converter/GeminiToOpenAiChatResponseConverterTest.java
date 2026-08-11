package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiToOpenAiChatResponseConverterTest {

    @Test
    void convertsGeminiCandidateToOpenAiAndPreservesRawGeminiUsage() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        GeminiToOpenAiChatResponseConverter converter = new GeminiToOpenAiChatResponseConverter(
                objectMapper, new GeminiUsageMapper());
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getUpstreamModel()).thenReturn("gemini-2.5-pro");
        String geminiBody = """
                {"candidates":[{"index":0,"content":{"parts":[
                  {"text":"I will call a tool"},
                  {"functionCall":{"name":"weather","args":{"city":"Beijing"}}}
                ]},"finishReason":"STOP"}],"usageMetadata":{
                  "promptTokenCount":10,"toolUsePromptTokenCount":2,"candidatesTokenCount":3,
                  "thoughtsTokenCount":1,"cachedContentTokenCount":2,"totalTokenCount":16,
                  "promptTokensDetails":[{"modality":"TEXT","tokenCount":7},
                    {"modality":"IMAGE","tokenCount":2}],
                  "toolUsePromptTokensDetails":[{"modality":"AUDIO","tokenCount":3}],
                  "candidatesTokensDetails":[{"modality":"TEXT","tokenCount":1},
                    {"modality":"IMAGE","tokenCount":2},{"modality":"AUDIO","tokenCount":1}]}}
                """;
        RelayHttpResponse upstreamResponse = new RelayHttpResponse(
                HttpStatus.OK, new HttpHeaders(), geminiBody, "gemini-request-1");

        RelayHttpResponse openAiResponse = converter.convert(relayContext, upstreamResponse);

        assertThat(openAiResponse.getUsageBody()).isEqualTo(geminiBody);
        assertThat(openAiResponse.getBody()).contains("\"object\":\"chat.completion\"");
        assertThat(openAiResponse.getBody()).contains("\"finish_reason\":\"tool_calls\"");
        assertThat(openAiResponse.getBody()).contains("\"name\":\"weather\"");
        assertThat(objectMapper.readTree(openAiResponse.getBody()).path("usage").path("prompt_tokens").asInt())
                .isEqualTo(12);
        assertThat(objectMapper.readTree(openAiResponse.getBody()).path("usage").path("completion_tokens").asInt())
                .isEqualTo(4);
        JsonNode usageNode = objectMapper.readTree(openAiResponse.getBody()).path("usage");
        assertThat(usageNode.path("prompt_tokens_details").path("image_tokens").asInt()).isEqualTo(2);
        assertThat(usageNode.path("prompt_tokens_details").path("audio_tokens").asInt()).isEqualTo(3);
        assertThat(usageNode.path("completion_tokens_details").path("image_tokens").asInt()).isEqualTo(2);
        assertThat(usageNode.path("completion_tokens_details").path("audio_tokens").asInt()).isEqualTo(1);
    }

    @Test
    void convertsGeminiSafetyBlockToClientArgumentError() {
        GeminiToOpenAiChatResponseConverter converter = new GeminiToOpenAiChatResponseConverter(
                new ObjectMapper(), new GeminiUsageMapper());
        RelayHttpResponse upstreamResponse = new RelayHttpResponse(
                HttpStatus.OK, new HttpHeaders(),
                "{\"candidates\":[],\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}", "gemini-request-2");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> converter.convert(null, upstreamResponse))
                .hasMessage("Request blocked by Gemini API: SAFETY");
    }
}
