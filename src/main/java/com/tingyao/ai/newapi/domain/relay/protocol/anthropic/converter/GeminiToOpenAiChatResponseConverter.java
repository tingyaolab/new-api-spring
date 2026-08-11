package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.model.GeminiUsageMapping;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 将 Gemini GenerateContent 非流式响应还原为 OpenAI Chat 响应。 */
@Component
public class GeminiToOpenAiChatResponseConverter {

    private final ObjectMapper objectMapper;
    private final GeminiUsageMapper geminiUsageMapper;

    public GeminiToOpenAiChatResponseConverter(ObjectMapper objectMapper,
                                                GeminiUsageMapper geminiUsageMapper) {
        this.objectMapper = objectMapper;
        this.geminiUsageMapper = geminiUsageMapper;
    }

    public RelayHttpResponse convert(RelayContext relayContext, RelayHttpResponse upstreamResponse) {
        try {
            JsonNode rootNode = objectMapper.readTree(upstreamResponse.getBody());
            if (!(rootNode instanceof ObjectNode geminiResponse)) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream response is invalid");
            }
            rejectEmptyGeminiResponse(geminiResponse);
            ObjectNode openAiResponse = buildOpenAiResponse(relayContext, geminiResponse);
            return new RelayHttpResponse(
                    upstreamResponse.getStatusCode(),
                    upstreamResponse.getHeaders(),
                    objectMapper.writeValueAsString(openAiResponse),
                    null,
                    upstreamResponse.getUsageBody(),
                    upstreamResponse.getUpstreamRequestId()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream response conversion failed");
        }
    }

    private void rejectEmptyGeminiResponse(ObjectNode geminiResponse) {
        JsonNode candidates = geminiResponse.path("candidates");
        if (candidates.isArray() && !candidates.isEmpty()) {
            return;
        }
        String blockReason = geminiResponse.path("promptFeedback").path("blockReason").asText();
        if (!blockReason.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request blocked by Gemini API: " + blockReason);
        }
        // Go 将没有候选项的成功响应视为上游空响应，而非正常的空消息。
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Gemini upstream returned empty candidates");
    }

    private ObjectNode buildOpenAiResponse(RelayContext relayContext, ObjectNode geminiResponse) {
        ObjectNode openAiResponse = objectMapper.createObjectNode();
        openAiResponse.put("id", createResponseId());
        openAiResponse.put("object", "chat.completion");
        openAiResponse.put("created", Instant.now().getEpochSecond());
        if (relayContext != null && relayContext.getUpstreamModel() != null) {
            openAiResponse.put("model", relayContext.getUpstreamModel());
        }
        appendChoices(geminiResponse.path("candidates"), openAiResponse);
        openAiResponse.set("usage", buildOpenAiUsage(relayContext, geminiResponse.path("usageMetadata")));
        return openAiResponse;
    }

    private String createResponseId() {
        return "chatcmpl-" + UUID.randomUUID().toString().replace("-", "");
    }

    private void appendChoices(JsonNode candidates, ObjectNode openAiResponse) {
        ArrayNode choices = openAiResponse.putArray("choices");
        boolean containsToolCall = false;
        for (JsonNode candidate : candidates) {
            ObjectNode choice = choices.addObject();
            choice.put("index", candidate.path("index").asInt());
            ObjectNode message = choice.putObject("message");
            message.put("role", "assistant");
            boolean candidateContainsToolCall = appendCandidateContent(candidate.path("content"), message);
            containsToolCall = containsToolCall || candidateContainsToolCall;
            choice.put("finish_reason", containsToolCall
                    ? "tool_calls"
                    : convertFinishReason(candidate.path("finishReason").asText()));
        }
    }

    private boolean appendCandidateContent(JsonNode content, ObjectNode message) {
        StringBuilder textContent = new StringBuilder();
        String reasoningContent = "";
        boolean[] appendedContent = new boolean[]{false};
        ArrayNode toolCalls = objectMapper.createArrayNode();
        if (content.path("parts").isArray()) {
            for (JsonNode part : content.path("parts")) {
                reasoningContent = appendGeminiPart(part, textContent, reasoningContent, appendedContent, toolCalls);
            }
        }
        message.put("content", textContent.toString());
        if (!reasoningContent.isBlank()) {
            message.put("reasoning_content", reasoningContent);
        }
        if (!toolCalls.isEmpty()) {
            message.set("tool_calls", toolCalls);
        }
        return !toolCalls.isEmpty();
    }

    private String appendGeminiPart(JsonNode part,
                                    StringBuilder textContent,
                                    String reasoningContent,
                                    boolean[] appendedContent,
                                    ArrayNode toolCalls) {
        JsonNode inlineData = part.get("inlineData");
        if (inlineData != null && inlineData.isObject()) {
            appendInlineData(inlineData, textContent, appendedContent);
            return reasoningContent;
        }
        JsonNode functionCall = part.get("functionCall");
        if (functionCall != null && functionCall.isObject()) {
            toolCalls.add(createToolCall(functionCall));
            return reasoningContent;
        }
        if (part.path("thought").asBoolean(false)) {
            return part.path("text").asText();
        }
        JsonNode executableCode = part.get("executableCode");
        if (executableCode != null && executableCode.isObject()) {
            appendContent(textContent, "```" + executableCode.path("language").asText() + "\n"
                    + executableCode.path("code").asText() + "\n```", appendedContent);
            return reasoningContent;
        }
        JsonNode codeExecutionResult = part.get("codeExecutionResult");
        if (codeExecutionResult != null && codeExecutionResult.isObject()) {
            appendContent(textContent, "```output\n" + codeExecutionResult.path("output").asText() + "\n```",
                    appendedContent);
            return reasoningContent;
        }
        String text = part.path("text").asText();
        if (!"\n".equals(text)) {
            appendContent(textContent, text, appendedContent);
        }
        return reasoningContent;
    }

    private void appendInlineData(JsonNode inlineData, StringBuilder content, boolean[] appendedContent) {
        String mimeType = inlineData.path("mimeType").asText();
        String data = inlineData.path("data").asText();
        String label = mimeType.startsWith("image") ? "![image]" : "[media]";
        appendContent(content, label + "(data:" + mimeType + ";base64," + data + ")", appendedContent);
    }

    private ObjectNode createToolCall(JsonNode functionCall) {
        ObjectNode toolCall = objectMapper.createObjectNode();
        toolCall.put("id", "call_" + UUID.randomUUID());
        toolCall.put("type", "function");
        ObjectNode function = toolCall.putObject("function");
        function.put("name", functionCall.path("name").asText());
        try {
            function.put("arguments", objectMapper.writeValueAsString(functionCall.path("args")));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini function call arguments are invalid");
        }
        return toolCall;
    }

    private void appendContent(StringBuilder content, String value, boolean[] appendedContent) {
        if (appendedContent[0]) {
            content.append('\n');
        }
        content.append(value);
        appendedContent[0] = true;
    }

    private String convertFinishReason(String geminiFinishReason) {
        return switch (geminiFinishReason) {
            case "", "STOP" -> "stop";
            case "MAX_TOKENS" -> "length";
            case "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "OTHER" -> "content_filter";
            default -> "content_filter";
        };
    }

    private ObjectNode buildOpenAiUsage(RelayContext relayContext, JsonNode usageMetadata) {
        GeminiUsageMapping mapping = geminiUsageMapper.map(
                usageMetadata, resolveEstimatedPromptTokens(relayContext));
        RelayUsageSnapshot usageSnapshot = mapping.getUsageSnapshot();
        ObjectNode usage = objectMapper.createObjectNode();
        usage.put("prompt_tokens", usageSnapshot.getPromptTokens());
        usage.put("completion_tokens", usageSnapshot.getCompletionTokens());
        usage.put("total_tokens", usageSnapshot.getTotalTokens());
        if (hasPromptDetails(mapping)) {
            ObjectNode promptDetails = usage.putObject("prompt_tokens_details");
            putPositive(promptDetails, "cached_tokens", usageSnapshot.getCachedTokens());
            putPositive(promptDetails, "text_tokens", mapping.getInputTextTokens());
            putPositive(promptDetails, "image_tokens", usageSnapshot.getImageTokens());
            putPositive(promptDetails, "audio_tokens", usageSnapshot.getAudioTokens());
        }
        if (hasCompletionDetails(mapping)) {
            ObjectNode completionDetails = usage.putObject("completion_tokens_details");
            putPositive(completionDetails, "reasoning_tokens", mapping.getReasoningTokens());
            putPositive(completionDetails, "text_tokens", mapping.getOutputTextTokens());
            putPositive(completionDetails, "image_tokens", usageSnapshot.getOutputImageTokens());
            putPositive(completionDetails, "audio_tokens", usageSnapshot.getCompletionAudioTokens());
        }
        return usage;
    }

    private boolean hasPromptDetails(GeminiUsageMapping mapping) {
        RelayUsageSnapshot usageSnapshot = mapping.getUsageSnapshot();
        return usageSnapshot.getCachedTokens() > 0
                || mapping.getInputTextTokens() > 0
                || usageSnapshot.getImageTokens() > 0
                || usageSnapshot.getAudioTokens() > 0;
    }

    private boolean hasCompletionDetails(GeminiUsageMapping mapping) {
        RelayUsageSnapshot usageSnapshot = mapping.getUsageSnapshot();
        return mapping.getReasoningTokens() > 0
                || mapping.getOutputTextTokens() > 0
                || usageSnapshot.getOutputImageTokens() > 0
                || usageSnapshot.getCompletionAudioTokens() > 0;
    }

    private void putPositive(ObjectNode target, String fieldName, int value) {
        if (value > 0) {
            target.put(fieldName, value);
        }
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
}
