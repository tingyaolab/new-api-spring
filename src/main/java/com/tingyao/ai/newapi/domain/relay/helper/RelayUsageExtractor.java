package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import org.springframework.stereotype.Service;

@Service
public class RelayUsageExtractor {

    private final ObjectMapper objectMapper;
    private final GeminiUsageMapper geminiUsageMapper;

    public RelayUsageExtractor(ObjectMapper objectMapper, GeminiUsageMapper geminiUsageMapper) {
        this.objectMapper = objectMapper;
        this.geminiUsageMapper = geminiUsageMapper;
    }

    public RelayUsageSnapshot extractNonStreamUsage(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }

        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            JsonNode usageNode = rootNode.get("usage");
            JsonNode geminiUsageNode = rootNode.get("usageMetadata");
            if ((usageNode == null || !usageNode.isObject()) && geminiUsageNode != null && geminiUsageNode.isObject()) {
                return extractGeminiUsage(geminiUsageNode);
            }
            if (usageNode == null || !usageNode.isObject()) {
                return null;
            }
            if (usageNode.has("input_tokens") || usageNode.has("output_tokens")) {
                if (usageNode.has("total_tokens")) {
                    return extractResponsesUsage(usageNode);
                }
                return extractAnthropicUsage(usageNode);
            }

            int promptTokens = readInt(usageNode, "prompt_tokens");
            int completionTokens = readInt(usageNode, "completion_tokens");
            int totalTokens = readInt(usageNode, "total_tokens");
            JsonNode promptDetailsNode = usageNode.get("prompt_tokens_details");
            int cachedTokens = readInt(promptDetailsNode, "cached_tokens");
            int cacheCreationTokens = Math.max(
                    readInt(promptDetailsNode, "cached_creation_tokens"),
                    readInt(promptDetailsNode, "cache_write_tokens")
            );
            int cacheCreation5mTokens = readInt(usageNode, "cache_creation_input_tokens_5m");
            int cacheCreation1hTokens = readInt(usageNode, "cache_creation_input_tokens_1h");
            int imageTokens = readInt(promptDetailsNode, "image_tokens");
            int audioTokens = readInt(promptDetailsNode, "audio_tokens");
            JsonNode completionDetailsNode = usageNode.get("completion_tokens_details");
            int outputImageTokens = readInt(completionDetailsNode, "image_tokens");
            int completionAudioTokens = readInt(completionDetailsNode, "audio_tokens");
            if (totalTokens <= 0) {
                totalTokens = promptTokens + completionTokens;
            }
            return new RelayUsageSnapshot(
                    promptTokens,
                    completionTokens,
                    totalTokens,
                    cachedTokens,
                    cacheCreationTokens,
                    cacheCreation5mTokens,
                    cacheCreation1hTokens,
                    imageTokens,
                    outputImageTokens,
                    audioTokens,
                    completionAudioTokens,
                    readText(usageNode, "usage_semantic"),
                    readDecimal(usageNode, "cost")
            );
        } catch (Exception exception) {
            return null;
        }
    }

    private RelayUsageSnapshot extractGeminiUsage(JsonNode usageNode) {
        return geminiUsageMapper.map(usageNode, 0).getUsageSnapshot();
    }

    /** Anthropic 输入额度不含缓存读取，缓存字段按独立倍率结算。 */
    private RelayUsageSnapshot extractAnthropicUsage(JsonNode usageNode) {
        int promptTokens = readInt(usageNode, "input_tokens");
        int completionTokens = readInt(usageNode, "output_tokens");
        int cacheCreationTokens = readInt(usageNode, "cache_creation_input_tokens");
        int cacheCreation5mTokens = readInt(usageNode.path("cache_creation"), "ephemeral_5m_input_tokens");
        int cacheCreation1hTokens = readInt(usageNode.path("cache_creation"), "ephemeral_1h_input_tokens");
        if (cacheCreationTokens == 0) {
            cacheCreationTokens = cacheCreation5mTokens + cacheCreation1hTokens;
        }
        return new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                promptTokens + completionTokens,
                readInt(usageNode, "cache_read_input_tokens"),
                cacheCreationTokens,
                cacheCreation5mTokens,
                cacheCreation1hTokens,
                0,
                0,
                0,
                "anthropic",
                null
        );
    }

    /** Responses 用量字段与 Anthropic 相似，但 total_tokens 与缓存路径不同。 */
    private RelayUsageSnapshot extractResponsesUsage(JsonNode usageNode) {
        int promptTokens = readInt(usageNode, "input_tokens");
        int completionTokens = readInt(usageNode, "output_tokens");
        int totalTokens = readInt(usageNode, "total_tokens");
        JsonNode inputDetailsNode = usageNode.path("input_tokens_details");
        JsonNode outputDetailsNode = usageNode.path("output_tokens_details");
        int cacheCreationTokens = Math.max(
                readInt(inputDetailsNode, "cached_creation_tokens"),
                readInt(inputDetailsNode, "cache_write_tokens")
        );
        if (totalTokens <= 0) {
            totalTokens = promptTokens + completionTokens;
        }
        return new RelayUsageSnapshot(
                promptTokens, completionTokens, totalTokens,
                readInt(inputDetailsNode, "cached_tokens"), cacheCreationTokens, 0, 0,
                readInt(inputDetailsNode, "image_tokens"), readInt(outputDetailsNode, "image_tokens"),
                readInt(inputDetailsNode, "audio_tokens"), readInt(outputDetailsNode, "audio_tokens"),
                "responses", null
        );
    }

    public RelayUsageSnapshot extractStreamUsageLine(String sseLine) {
        if (sseLine == null || sseLine.isBlank()) {
            return null;
        }

        String trimmedLine = sseLine.trim();
        if (!trimmedLine.startsWith("data:")) {
            return null;
        }

        String payload = trimmedLine.substring(5).trim();
        if (payload.isEmpty() || "[DONE]".equals(payload)) {
            return null;
        }
        return extractNonStreamUsage(payload);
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

    private String readText(JsonNode node, String fieldName) {
        if (node == null) {
            return null;
        }
        JsonNode fieldNode = node.get(fieldName);
        if (fieldNode == null || !fieldNode.isTextual()) {
            return null;
        }
        return fieldNode.asText();
    }

    private java.math.BigDecimal readDecimal(JsonNode node, String fieldName) {
        if (node == null) {
            return null;
        }
        JsonNode fieldNode = node.get(fieldName);
        if (fieldNode == null || !fieldNode.isNumber()) {
            return null;
        }
        return fieldNode.decimalValue();
    }
}
