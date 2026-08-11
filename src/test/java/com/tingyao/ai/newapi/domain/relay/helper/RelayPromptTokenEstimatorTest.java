package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RelayPromptTokenEstimatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RelayPromptTokenEstimator estimator = new RelayPromptTokenEstimator();

    @Test
    void shouldEstimateCompletionsStringPrompt() throws Exception {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setPrompt(objectMapper.readTree("\"12345678\""));

        assertThat(estimator.estimate(request)).isEqualTo(2);
    }

    @Test
    void shouldAccumulateCompletionsPromptArray() throws Exception {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setPrompt(objectMapper.readTree("[\"1234\",\"5678\"]"));

        assertThat(estimator.estimate(request)).isEqualTo(2);
    }

    @Test
    void shouldIncludeToolDefinitionAndFixedOverhead() throws Exception {
        RelayChatCompletionRequest request = chatRequest("gpt-4o", "hello");
        int messageTokens = estimator.estimate(request);
        request.setTools(objectMapper.readTree("""
                [{"type":"function","function":{"name":"weather","description":"Get weather",
                  "parameters":{"type":"object","properties":{"city":{"type":"string"}}}}}]
                """));

        assertThat(estimator.estimate(request) - messageTokens).isGreaterThanOrEqualTo(8);
    }

    @Test
    void shouldUseGoFallbackTokensForMultimediaParts() throws Exception {
        RelayChatCompletionRequest request = chatRequest("gpt-4o", null);
        request.getMessages().get(0).setContent(objectMapper.readTree("""
                [
                  {"type":"image_url","image_url":{"url":"https://example.com/image.png"}},
                  {"type":"input_audio","input_audio":{"data":"AQID","format":"wav"}},
                  {"type":"video_url","video_url":{"url":"https://example.com/video.mp4"}},
                  {"type":"file","file":{"file_data":"data:application/pdf;base64,AQID"}}
                ]
                """));

        assertThat(estimator.estimate(request)).isEqualTo(12_804);
    }

    @Test
    void shouldIgnoreMediaPartsWithoutGoCompatibleSource() throws Exception {
        RelayChatCompletionRequest request = chatRequest("gpt-4o", null);
        request.getMessages().get(0).setContent(objectMapper.readTree("""
                [
                  {"type":"image_url","image_url":{}},
                  {"type":"input_audio","input_audio":{"format":"wav"}},
                  {"type":"video_url","video_url":{}},
                  {"type":"file","file":{"file_id":"file-1"}}
                ]
                """));

        assertThat(estimator.estimate(request)).isEqualTo(5);
    }

    @Test
    void shouldNotCountResponseFormat() throws Exception {
        RelayChatCompletionRequest request = objectMapper.readValue("""
                {"model":"gpt-4o","messages":[{"role":"user","content":"hello"}],
                 "response_format":{"type":"json_schema","json_schema":{"name":"large-schema"}}}
                """, RelayChatCompletionRequest.class);

        assertThat(estimator.estimate(request)).isEqualTo(7);
    }

    @Test
    void shouldEstimateEmbeddingInputFromNativeProtocolField() throws Exception {
        ObjectNode rootNode = (ObjectNode) objectMapper.readTree(
                "{\"model\":\"text-embedding-3-small\",\"input\":[\"first\",\"second\"]}");
        RelayChatCompletionRequest contextRequest = chatRequest("text-embedding-3-small", null);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/embeddings");

        assertThat(estimator.estimate(validatedRequest)).isEqualTo(3);
    }

    @Test
    void shouldEstimateRerankQueryAndDocumentsFromNativeFields() throws Exception {
        ObjectNode rootNode = (ObjectNode) objectMapper.readTree(
                "{\"model\":\"rerank-v3\",\"query\":\"what?\",\"documents\":[\"document\"]}");
        RelayChatCompletionRequest contextRequest = chatRequest("rerank-v3", null);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/rerank");

        assertThat(estimator.estimate(validatedRequest)).isEqualTo(4);
    }

    @Test
    void shouldEstimateResponsesInstructionsAndToolsFromNativeFields() throws Exception {
        ObjectNode rootNode = (ObjectNode) objectMapper.readTree("""
                {"model":"gpt-4o","input":[{"role":"user","content":[
                  {"type":"input_text","text":"hello"}]}],
                 "instructions":"system instruction",
                 "tools":[{"type":"function","name":"lookup"}]}
                """);
        RelayChatCompletionRequest contextRequest = chatRequest("gpt-4o", null);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/responses");

        assertThat(estimator.estimate(validatedRequest)).isGreaterThan(8);
    }

    @Test
    void shouldEstimateResponsesImageAndFileUrlVariants() throws Exception {
        ObjectNode rootNode = (ObjectNode) objectMapper.readTree("""
                {"model":"gpt-4o","input":[{"role":"user","content":[
                  {"type":"input_text","text":"hello"},
                  {"type":"input_image","image_url":"https://example.com/first.png"},
                  {"type":"input_image","image_url":{"url":"https://example.com/second.png"}},
                  {"type":"input_file","file_url":"https://example.com/first.pdf"},
                  {"type":"input_file","file_url":{"url":"https://example.com/second.pdf"}}]}]}
                """);
        RelayChatCompletionRequest contextRequest = chatRequest("gpt-4o", null);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/responses");

        assertThat(estimator.estimate(validatedRequest)).isEqualTo(8_704);
    }

    private RelayChatCompletionRequest chatRequest(String model, String content) throws Exception {
        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        if (content != null) {
            message.setContent(objectMapper.readTree(objectMapper.writeValueAsString(content)));
        }
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel(model);
        request.setMessages(List.of(message));
        return request;
    }
}
