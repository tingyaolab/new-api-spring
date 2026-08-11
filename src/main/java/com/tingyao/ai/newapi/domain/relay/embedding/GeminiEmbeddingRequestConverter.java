package com.tingyao.ai.newapi.domain.relay.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 将 OpenAI Embeddings 请求转换为 Gemini 批量嵌入请求。 */
@Component
public class GeminiEmbeddingRequestConverter {

    private static final Set<String> DIMENSION_SUPPORTED_MODELS = Set.of(
            "text-embedding-004",
            "gemini-embedding-exp-03-07",
            "gemini-embedding-001"
    );

    private final ObjectMapper objectMapper;

    public GeminiEmbeddingRequestConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ObjectNode convert(RelayContext relayContext, ValidatedEmbeddingRelayRequest validatedRequest) {
        List<String> inputs = resolveInputs(validatedRequest.getRequest().getInput());
        if (inputs.isEmpty()) {
            throw invalidInput();
        }

        ObjectNode batchRequest = objectMapper.createObjectNode();
        ArrayNode requests = batchRequest.putArray("requests");
        for (String input : inputs) {
            ObjectNode requestNode = requests.addObject();
            requestNode.put("model", "models/" + relayContext.getUpstreamModel());
            requestNode.putObject("content").putArray("parts").addObject().put("text", input);
            appendDimensions(requestNode, relayContext.getUpstreamModel(), validatedRequest.getRequest().getDimensions());
        }
        return batchRequest;
    }

    private List<String> resolveInputs(JsonNode inputNode) {
        if (inputNode.isTextual()) {
            return List.of(inputNode.asText());
        }
        if (!inputNode.isArray()) {
            return List.of();
        }
        java.util.ArrayList<String> inputs = new java.util.ArrayList<>();
        for (JsonNode inputItem : inputNode) {
            if (inputItem.isTextual()) {
                inputs.add(inputItem.asText());
            }
        }
        return inputs;
    }

    private void appendDimensions(ObjectNode requestNode, String upstreamModel, Integer dimensions) {
        if (dimensions != null && dimensions > 0 && DIMENSION_SUPPORTED_MODELS.contains(upstreamModel)) {
            requestNode.put("outputDimensionality", dimensions);
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
