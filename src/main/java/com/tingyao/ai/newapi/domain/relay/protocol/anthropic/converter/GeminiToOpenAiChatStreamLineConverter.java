package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.model.GeminiUsageMapping;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import java.time.Instant;
import java.util.UUID;

/** 将 Gemini SSE 数据负载转换为 OpenAI Chat chunk，并累计 Gemini 原始用量。 */
public class GeminiToOpenAiChatStreamLineConverter {

    private static final String GEMINI_USAGE_SEMANTIC = "gemini";

    private final ObjectMapper objectMapper;
    private final RelayOutputTokenEstimator outputTokenEstimator;
    private final GeminiUsageMapper geminiUsageMapper;
    private final StringBuilder responseText = new StringBuilder();

    private String responseId;
    private long created;
    private String model = "";
    private int estimatedPromptTokens;
    private int imageCount;
    private boolean receivedPayload;
    private GeminiUsageMapping latestGeminiMapping;
    private RelayUsageSnapshot latestGeminiUsage;

    public GeminiToOpenAiChatStreamLineConverter(ObjectMapper objectMapper,
                                                  RelayOutputTokenEstimator outputTokenEstimator,
                                                  GeminiUsageMapper geminiUsageMapper) {
        this.objectMapper = objectMapper;
        this.outputTokenEstimator = outputTokenEstimator;
        this.geminiUsageMapper = geminiUsageMapper;
    }

    public void initialize(RelayContext relayContext) {
        // Go 在整个上游流中复用同一个 OpenAI 响应标识和创建时间。
        responseId = "chatcmpl-" + UUID.randomUUID().toString().replace("-", "");
        created = Instant.now().getEpochSecond();
        model = relayContext == null || relayContext.getUpstreamModel() == null
                ? ""
                : relayContext.getUpstreamModel();
        estimatedPromptTokens = resolveEstimatedPromptTokens(relayContext);
    }

    public String convert(String upstreamLine) {
        String payload = extractDataPayload(upstreamLine);
        if (payload == null || payload.isEmpty() || "[DONE]".equals(payload)) {
            return null;
        }
        ObjectNode geminiResponse = parseGeminiResponse(payload);
        receivedPayload = true;
        // 原始 metadata 只用于结算，正常 chunk 不提前向 Claude 客户端暴露 usage。
        updateGeminiUsage(geminiResponse.path("usageMetadata"));

        ObjectNode openAiResponse = createOpenAiResponse();
        ArrayNode choices = openAiResponse.putArray("choices");
        JsonNode candidates = geminiResponse.path("candidates");
        if (candidates.isArray()) {
            for (JsonNode candidate : candidates) {
                appendChoice(candidate, choices);
            }
        }
        return "data: " + serialize(openAiResponse);
    }

    public RelayUsageSnapshot getLatestGeminiUsage() {
        return latestGeminiUsage;
    }

    public RelayUsageSnapshot resolveFinalUsage() {
        if (!receivedPayload) {
            return null;
        }
        if (latestGeminiUsage == null) {
            // Go 在上游未返回有效 metadata 时按已输出内容做本地回退。
            int completionTokens = estimateFallbackCompletionTokens();
            return createGeminiUsage(estimatedPromptTokens, completionTokens,
                    estimatedPromptTokens + completionTokens, 0);
        }
        int completionTokens = latestGeminiUsage.getCompletionTokens();
        if (completionTokens <= 0 && hasGeneratedOutput()) {
            // metadata 的 completion 为零但确有输出时，不能将输出侧结算为零。
            completionTokens = estimateFallbackCompletionTokens();
            int totalTokens = latestGeminiUsage.getPromptTokens() + completionTokens;
            return copyGeminiUsageWithCompletion(latestGeminiUsage, completionTokens, totalTokens);
        }
        return latestGeminiUsage;
    }

    public String buildFinalOpenAiLine(RelayUsageSnapshot finalUsage) {
        if (!receivedPayload || finalUsage == null) {
            return null;
        }
        ObjectNode openAiResponse = createOpenAiResponse();
        // B2 状态机以无 choices 的末尾 usage chunk 统一关闭 Claude 内容块。
        openAiResponse.putArray("choices");
        openAiResponse.set("usage", createOpenAiUsage(finalUsage));
        return "data: " + serialize(openAiResponse);
    }

    private ObjectNode parseGeminiResponse(String payload) {
        try {
            // SSE event 必须是单个 JSON 对象，数组和标量均视为上游坏响应。
            JsonNode rootNode = objectMapper.readTree(payload);
            if (rootNode instanceof ObjectNode objectNode) {
                return objectNode;
            }
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini stream response is invalid");
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini stream response is invalid");
    }

    private ObjectNode createOpenAiResponse() {
        ObjectNode response = objectMapper.createObjectNode();
        response.put("id", responseId == null ? "chatcmpl-" + UUID.randomUUID().toString().replace("-", "") : responseId);
        response.put("object", "chat.completion.chunk");
        response.put("created", created == 0L ? Instant.now().getEpochSecond() : created);
        if (!model.isBlank()) {
            response.put("model", model);
        }
        return response;
    }

    private void appendChoice(JsonNode candidate, ArrayNode choices) {
        ObjectNode choice = choices.addObject();
        choice.put("index", candidate.path("index").asInt());
        ObjectNode delta = choice.putObject("delta");
        StringBuilder content = new StringBuilder();
        boolean[] hasContent = new boolean[]{false};
        boolean containsToolCall = false;
        boolean containsThought = false;
        ArrayNode toolCalls = objectMapper.createArrayNode();

        // Gemini 一个 candidate 的多个 part 在 OpenAI chunk 中合并为同一 delta。
        JsonNode parts = candidate.path("content").path("parts");
        if (parts.isArray()) {
            for (JsonNode part : parts) {
                // 统计始终读取 Gemini 原始 part，避免中间 OpenAI 语义污染结算。
                trackGeneratedPart(part);
                if (part.path("inlineData").isObject()) {
                    appendInlineData(part.path("inlineData"), content, hasContent);
                    continue;
                }
                if (part.path("functionCall").isObject()) {
                    // Gemini functionCall 的 args 是对象，OpenAI tool_calls 需要 JSON 字符串。
                    appendToolCall(part.path("functionCall"), toolCalls);
                    containsToolCall = true;
                    continue;
                }
                if (part.path("thought").asBoolean(false)) {
                    appendContent(content, part.path("text").asText(), hasContent);
                    containsThought = true;
                    continue;
                }
                if (part.path("executableCode").isObject()) {
                    JsonNode executableCode = part.path("executableCode");
                    appendContent(content, "```" + executableCode.path("language").asText() + "\n"
                            + executableCode.path("code").asText() + "\n```\n", hasContent);
                    continue;
                }
                if (part.path("codeExecutionResult").isObject()) {
                    appendContent(content, "```output\n" + part.path("codeExecutionResult").path("output").asText()
                            + "\n```\n", hasContent);
                    continue;
                }
                String text = part.path("text").asText();
                if (!"\n".equals(text)) {
                    appendContent(content, text, hasContent);
                }
            }
        }
        if (containsThought) {
            // Go 任一 part 标记 thought 时将该 choice 作为 reasoning content 输出。
            delta.put("reasoning_content", content.toString());
        } else {
            delta.put("content", content.toString());
        }
        if (!toolCalls.isEmpty()) {
            delta.set("tool_calls", toolCalls);
        }
        String finishReason = convertFinishReason(candidate.path("finishReason").asText());
        if (containsToolCall) {
            choice.put("finish_reason", "tool_calls");
        } else if (finishReason != null) {
            choice.put("finish_reason", finishReason);
        }
    }

    private void appendInlineData(JsonNode inlineData, StringBuilder content, boolean[] hasContent) {
        String mimeType = inlineData.path("mimeType").asText();
        if (!mimeType.startsWith("image")) {
            return;
        }
        appendContent(content, "![image](data:" + mimeType + ";base64," + inlineData.path("data").asText() + ")",
                hasContent);
    }

    private void appendToolCall(JsonNode functionCall, ArrayNode toolCalls) {
        ObjectNode toolCall = toolCalls.addObject();
        toolCall.put("index", toolCalls.size() - 1);
        toolCall.put("id", "call_" + UUID.randomUUID());
        toolCall.put("type", "function");
        ObjectNode function = toolCall.putObject("function");
        function.put("name", functionCall.path("name").asText());
        function.put("arguments", serialize(functionCall.path("args")));
    }

    private void trackGeneratedPart(JsonNode part) {
        JsonNode inlineData = part.path("inlineData");
        if (inlineData.isObject() && !inlineData.path("mimeType").asText().isBlank()) {
            imageCount++;
        }
        String text = part.path("text").asText();
        if (!text.isEmpty()) {
            responseText.append(text);
        }
    }

    private void updateGeminiUsage(JsonNode usageMetadata) {
        if (!geminiUsageMapper.hasUsageTokens(usageMetadata)) {
            return;
        }
        latestGeminiMapping = geminiUsageMapper.map(usageMetadata, estimatedPromptTokens);
        latestGeminiUsage = latestGeminiMapping.getUsageSnapshot();
    }

    private RelayUsageSnapshot createGeminiUsage(int promptTokens,
                                                  int completionTokens,
                                                  int totalTokens,
                                                  int cachedTokens) {
        return new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                totalTokens,
                cachedTokens,
                0,
                0,
                0,
                0,
                0,
                0,
                GEMINI_USAGE_SEMANTIC,
                null
        );
    }

    private ObjectNode createOpenAiUsage(RelayUsageSnapshot usageSnapshot) {
        ObjectNode usage = objectMapper.createObjectNode();
        usage.put("prompt_tokens", usageSnapshot.getPromptTokens());
        usage.put("completion_tokens", usageSnapshot.getCompletionTokens());
        usage.put("total_tokens", usageSnapshot.getTotalTokens());
        if (usageSnapshot.getCachedTokens() > 0) {
            usage.putObject("prompt_tokens_details").put("cached_tokens", usageSnapshot.getCachedTokens());
        }
        appendOpenAiUsageDetails(usage, usageSnapshot);
        return usage;
    }

    private void appendOpenAiUsageDetails(ObjectNode usage, RelayUsageSnapshot usageSnapshot) {
        ObjectNode promptDetails = usage.has("prompt_tokens_details")
                ? (ObjectNode) usage.path("prompt_tokens_details")
                : objectMapper.createObjectNode();
        putPositive(promptDetails, "text_tokens",
                latestGeminiMapping == null ? 0 : latestGeminiMapping.getInputTextTokens());
        putPositive(promptDetails, "image_tokens", usageSnapshot.getImageTokens());
        putPositive(promptDetails, "audio_tokens", usageSnapshot.getAudioTokens());
        if (!promptDetails.isEmpty()) {
            usage.set("prompt_tokens_details", promptDetails);
        }

        ObjectNode completionDetails = objectMapper.createObjectNode();
        int reasoningTokens = latestGeminiMapping == null ? 0 : latestGeminiMapping.getReasoningTokens();
        if (reasoningTokens > 0) {
            // 仅供客户端 Claude usage 转换使用，内部快照仍是 Gemini 语义。
            completionDetails.put("reasoning_tokens", reasoningTokens);
        }
        putPositive(completionDetails, "text_tokens",
                latestGeminiMapping == null ? 0 : latestGeminiMapping.getOutputTextTokens());
        putPositive(completionDetails, "image_tokens", usageSnapshot.getOutputImageTokens());
        putPositive(completionDetails, "audio_tokens", usageSnapshot.getCompletionAudioTokens());
        if (!completionDetails.isEmpty()) {
            usage.set("completion_tokens_details", completionDetails);
        }
    }

    private void putPositive(ObjectNode target, String fieldName, int value) {
        if (value > 0) {
            target.put(fieldName, value);
        }
    }

    private RelayUsageSnapshot copyGeminiUsageWithCompletion(RelayUsageSnapshot usageSnapshot,
                                                              int completionTokens,
                                                              int totalTokens) {
        // 本地补齐输出总量时，必须保留上游已经返回的多模态计量明细。
        return new RelayUsageSnapshot(
                usageSnapshot.getPromptTokens(),
                completionTokens,
                totalTokens,
                usageSnapshot.getCachedTokens(),
                usageSnapshot.getCacheCreationTokens(),
                usageSnapshot.getCacheCreation5mTokens(),
                usageSnapshot.getCacheCreation1hTokens(),
                usageSnapshot.getImageTokens(),
                usageSnapshot.getOutputImageTokens(),
                usageSnapshot.getAudioTokens(),
                usageSnapshot.getCompletionAudioTokens(),
                usageSnapshot.getUsageSemantic(),
                usageSnapshot.getCost()
        );
    }

    private int estimateFallbackCompletionTokens() {
        int completionTokens = outputTokenEstimator.estimateByModel(model, responseText.toString());
        if (imageCount > 0 && completionTokens == 0) {
            // Go 对仅图片输出使用每张 1400 token 的兜底值。
            return imageCount * 1400;
        }
        return completionTokens;
    }

    private boolean hasGeneratedOutput() {
        return responseText.length() > 0 || imageCount > 0;
    }

    private int resolveEstimatedPromptTokens(RelayContext relayContext) {
        if (relayContext == null) {
            return 0;
        }
        BillingSession billingSession = relayContext.getBillingSession();
        if (billingSession == null || billingSession.getSnapshot() == null) {
            return 0;
        }
        return Math.max(billingSession.getSnapshot().getPromptTokens(), 0);
    }

    private String convertFinishReason(String finishReason) {
        return switch (finishReason) {
            case "", "STOP" -> null;
            case "MAX_TOKENS" -> "length";
            case "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "OTHER" -> "content_filter";
            default -> "content_filter";
        };
    }

    private void appendContent(StringBuilder content, String value, boolean[] hasContent) {
        if (hasContent[0]) {
            content.append('\n');
        }
        content.append(value);
        hasContent[0] = true;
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

    private String serialize(JsonNode value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini stream response cannot be serialized");
        }
    }
}
