package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RelayRequestTextExtractorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RelayRequestTextExtractor extractor = new RelayRequestTextExtractor();

    @Test
    void extractsEmbeddingAndModerationStringInputs() throws Exception {
        JsonNode rootNode = objectMapper.readTree("{\"input\":[\"first\",1,\"second\"]}");

        assertThat(extractor.extract(rootNode, "/v1/embeddings")).containsExactly("first", "second");
        assertThat(extractor.extract(rootNode, "/v1/moderations")).containsExactly("first", "second");
    }

    @Test
    void extractsRerankDocumentsBeforeQuery() throws Exception {
        JsonNode rootNode = objectMapper.readTree(
                "{\"query\":\"question\",\"documents\":[\"first\",{\"text\":\"second\"}]}");

        assertThat(extractor.extract(rootNode, "/v1/rerank"))
                .containsExactly("first", "{\"text\":\"second\"}", "question");
    }

    @Test
    void extractsResponsesNativeTextFieldsInGoOrder() throws Exception {
        JsonNode rootNode = objectMapper.readTree("""
                {"input":[{"content":[{"type":"input_text","text":"input"},
                  {"type":"input_image","image_url":"https://example.com/image.png"}]}],
                 "instructions":"instruction","metadata":{"tenant":"demo"},
                 "text":{"format":{"type":"text"}},"tool_choice":"auto",
                 "prompt":{"id":"pmpt_1"},"tools":[{"type":"web_search"}]}
                """);

        assertThat(extractor.extract(rootNode, "/v1/responses")).containsExactly(
                "input",
                "\"instruction\"",
                "{\"tenant\":\"demo\"}",
                "{\"format\":{\"type\":\"text\"}}",
                "\"auto\"",
                "{\"id\":\"pmpt_1\"}",
                "[{\"type\":\"web_search\"}]"
        );
    }

    @Test
    void extractsCompactInstructionsAndRawInput() throws Exception {
        JsonNode rootNode = objectMapper.readTree(
                "{\"instructions\":\"compact this\",\"input\":[{\"role\":\"user\",\"content\":\"hello\"}]}");

        assertThat(extractor.extract(rootNode, "/v1/responses/compact")).containsExactly(
                "\"compact this\"",
                "[{\"role\":\"user\",\"content\":\"hello\"}]"
        );
    }

    @Test
    void ignoresUnknownProtocolPath() throws Exception {
        JsonNode rootNode = objectMapper.readTree("{\"input\":\"hello\"}");

        assertThat(extractor.extract(rootNode, "/v1/chat/completions")).isEqualTo(List.of());
    }
}
