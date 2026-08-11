package com.tingyao.ai.newapi.domain.relay.embedding;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.embedding.EmbeddingRequest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiEmbeddingRequestConverterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GeminiEmbeddingRequestConverter converter = new GeminiEmbeddingRequestConverter(objectMapper);

    @Test
    void convertsStringArrayToGeminiBatchRequestAndKeepsSupportedDimensions() throws Exception {
        ValidatedEmbeddingRelayRequest request = request("[\"first\",\"second\"]", 512);

        ObjectNode converted = converter.convert(relayContext("gemini-embedding-001"), request);

        assertThat(converted.path("requests")).hasSize(2);
        assertThat(converted.path("requests").get(0).path("model").asText())
                .isEqualTo("models/gemini-embedding-001");
        assertThat(converted.path("requests").get(1).path("content").path("parts").get(0).path("text").asText())
                .isEqualTo("second");
        assertThat(converted.path("requests").get(0).path("outputDimensionality").asInt()).isEqualTo(512);
    }

    @Test
    void ignoresDimensionsForModelsWithoutGeminiDimensionSupport() throws Exception {
        ObjectNode converted = converter.convert(relayContext("embedding-legacy"), request("\"text\"", 128));

        assertThat(converted.path("requests").get(0).has("outputDimensionality")).isFalse();
    }

    private ValidatedEmbeddingRelayRequest request(String input, Integer dimensions) throws Exception {
        ObjectNode rootNode = objectMapper.createObjectNode();
        rootNode.put("model", "embedding-model");
        rootNode.set("input", objectMapper.readTree(input));
        EmbeddingRequest request = objectMapper.treeToValue(rootNode, EmbeddingRequest.class);
        request.setDimensions(dimensions);
        return new ValidatedEmbeddingRelayRequest(request, rootNode,
                rootNode.toString().getBytes(StandardCharsets.UTF_8));
    }

    private RelayContext relayContext(String upstreamModel) {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(24);
        return new RelayContext(new TokenContext(1, 1, "token", 100, 0, false, false,
                null, "default", false, null, -1L, false), null, "default", "embedding-model",
                upstreamModel, 0, null, channel);
    }
}
