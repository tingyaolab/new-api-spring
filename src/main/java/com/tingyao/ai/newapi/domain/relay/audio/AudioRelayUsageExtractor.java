package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import org.springframework.stereotype.Component;
@Component
public class AudioRelayUsageExtractor {

    private final ObjectMapper objectMapper;

    public AudioRelayUsageExtractor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AudioRelayUsageSnapshot extract(RelayHttpResponse relayHttpResponse) {
        if (relayHttpResponse == null || relayHttpResponse.getBody() == null || relayHttpResponse.getBody().isBlank()) {
            return null;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(relayHttpResponse.getBody());
            JsonNode usageNode = rootNode.get("usage");
            if (usageNode == null || usageNode.isNull()) {
                return null;
            }
            int inputTokens = firstPositive(readInt(usageNode, "input_tokens"), readInt(usageNode, "prompt_tokens"));
            int outputTokens = firstPositive(readInt(usageNode, "output_tokens"), readInt(usageNode, "completion_tokens"));
            int totalTokens = readInt(usageNode, "total_tokens");
            if (totalTokens <= 0) {
                totalTokens = inputTokens + outputTokens;
            }

            JsonNode inputDetailsNode = firstNode(usageNode.get("input_tokens_details"), usageNode.get("prompt_tokens_details"));
            JsonNode outputDetailsNode = firstNode(usageNode.get("output_tokens_details"), usageNode.get("completion_tokens_details"));
            int inputAudioTokens = readInt(inputDetailsNode, "audio_tokens");
            int outputAudioTokens = readInt(outputDetailsNode, "audio_tokens");
            int inputTextTokens = firstPositive(readInt(inputDetailsNode, "text_tokens"), inputTokens - inputAudioTokens);
            int outputTextTokens = firstPositive(readInt(outputDetailsNode, "text_tokens"), outputTokens - outputAudioTokens);
            return new AudioRelayUsageSnapshot(
                    Math.max(inputTextTokens, 0),
                    Math.max(outputTextTokens, 0),
                    Math.max(inputAudioTokens, 0),
                    Math.max(outputAudioTokens, 0),
                    totalTokens
            );
        } catch (Exception exception) {
            return null;
        }
    }

    private JsonNode firstNode(JsonNode firstNode, JsonNode secondNode) {
        return firstNode == null || firstNode.isNull() ? secondNode : firstNode;
    }

    private int firstPositive(int firstValue, int secondValue) {
        return firstValue > 0 ? firstValue : secondValue;
    }

    private int readInt(JsonNode node, String fieldName) {
        if (node == null) {
            return 0;
        }
        JsonNode fieldNode = node.get(fieldName);
        if (fieldNode == null || !fieldNode.canConvertToInt()) {
            return 0;
        }
        return fieldNode.intValue();
    }
}
