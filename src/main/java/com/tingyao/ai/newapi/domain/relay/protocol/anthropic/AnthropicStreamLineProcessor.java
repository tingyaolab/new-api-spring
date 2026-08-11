package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;

/** 按 Claude 事件语义重建 SSE，并合并分散在不同事件中的用量。 */
public class AnthropicStreamLineProcessor implements RelayStreamLineProcessor {

    private final ObjectMapper objectMapper;
    private int promptTokens;
    private int completionTokens;
    private int cachedTokens;
    private int cacheCreationTokens;
    private int cacheCreation5mTokens;
    private int cacheCreation1hTokens;

    public AnthropicStreamLineProcessor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public RelayStreamProcessedLine process(String upstreamLine) {
        String payload = extractDataPayload(upstreamLine);
        if (payload == null || payload.isEmpty() || "[DONE]".equals(payload)) {
            return RelayStreamProcessedLine.suppress();
        }

        ObjectNode event = parseEvent(payload);
        rejectClaudeError(event);
        String eventType = event.path("type").asText();
        RelayUsageSnapshot usageSnapshot = null;
        String responsePayload = payload;
        if ("message_start".equals(eventType)) {
            mergeUsage(event.path("message").path("usage"));
            usageSnapshot = currentUsage();
        } else if ("message_delta".equals(eventType)) {
            mergeUsage(event.path("usage"));
            patchMessageDeltaUsage(event);
            responsePayload = serializeEvent(event);
            usageSnapshot = currentUsage();
        }

        // Go 的 ClaudeChunkData 根据负载 type 重建 event，而不是保留上游 event 行。
        String responseContent = "event: " + eventType + "\n"
                + "data: " + responsePayload + "\n\n";
        return RelayStreamProcessedLine.forward(responseContent, usageSnapshot);
    }

    /** Go 检测到 Claude 错误事件后会停止扫描，不能将其当作正常响应转发。 */
    private void rejectClaudeError(ObjectNode event) {
        String errorType = event.path("error").path("type").asText();
        if (errorType.isBlank()) {
            return;
        }
        String message = event.path("error").path("message").asText(errorType);
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Anthropic stream error: " + message);
    }

    private String extractDataPayload(String upstreamLine) {
        if (upstreamLine == null) {
            return null;
        }
        String trimmedLine = upstreamLine.trim();
        if (!trimmedLine.startsWith("data:")) {
            return null;
        }
        return trimmedLine.substring(5).trim();
    }

    private ObjectNode parseEvent(String payload) {
        try {
            JsonNode event = objectMapper.readTree(payload);
            if (event instanceof ObjectNode objectNode) {
                return objectNode;
            }
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Anthropic stream event is invalid");
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Anthropic stream event is invalid");
    }

    private void mergeUsage(JsonNode usage) {
        if (usage == null || !usage.isObject()) {
            return;
        }
        promptTokens = mergePositiveValue(promptTokens, usage, "input_tokens");
        completionTokens = mergePositiveValue(completionTokens, usage, "output_tokens");
        cachedTokens = mergePositiveValue(cachedTokens, usage, "cache_read_input_tokens");
        cacheCreationTokens = mergePositiveValue(cacheCreationTokens, usage, "cache_creation_input_tokens");
        JsonNode cacheCreation = usage.path("cache_creation");
        cacheCreation5mTokens = mergePositiveValue(
                cacheCreation5mTokens, cacheCreation, "ephemeral_5m_input_tokens");
        cacheCreation1hTokens = mergePositiveValue(
                cacheCreation1hTokens, cacheCreation, "ephemeral_1h_input_tokens");
        if (cacheCreationTokens == 0) {
            cacheCreationTokens = cacheCreation5mTokens + cacheCreation1hTokens;
        }
    }

    private int mergePositiveValue(int currentValue, JsonNode source, String fieldName) {
        int upstreamValue = source.path(fieldName).asInt(0);
        return upstreamValue > 0 ? upstreamValue : currentValue;
    }

    private void patchMessageDeltaUsage(ObjectNode event) {
        ObjectNode usage = event.with("usage");
        putIfMissingPositive(usage, "input_tokens", promptTokens);
        putIfMissingPositive(usage, "cache_read_input_tokens", cachedTokens);
        putIfMissingPositive(usage, "cache_creation_input_tokens", cacheCreationTokens);
        ObjectNode cacheCreation = usage.with("cache_creation");
        putIfMissingPositive(cacheCreation, "ephemeral_5m_input_tokens", cacheCreation5mTokens);
        putIfMissingPositive(cacheCreation, "ephemeral_1h_input_tokens", cacheCreation1hTokens);
    }

    private void putIfMissingPositive(ObjectNode target, String fieldName, int value) {
        if (value <= 0 || target.path(fieldName).asInt(0) > 0) {
            return;
        }
        target.put(fieldName, value);
    }

    private String serializeEvent(ObjectNode event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Anthropic stream event cannot be serialized");
        }
    }

    private RelayUsageSnapshot currentUsage() {
        return new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                promptTokens + completionTokens,
                cachedTokens,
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
}
