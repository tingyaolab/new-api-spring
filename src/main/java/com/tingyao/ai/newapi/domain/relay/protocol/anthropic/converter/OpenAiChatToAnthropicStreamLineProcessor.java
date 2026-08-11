package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import java.util.ArrayList;
import java.util.List;

/** 以 Go OpenAI Chat 到 Claude 的状态机转换单次 SSE 响应。 */
public class OpenAiChatToAnthropicStreamLineProcessor implements RelayStreamLineProcessor {

    private static final String LAST_TYPE_NONE = "none";
    private static final String LAST_TYPE_TEXT = "text";
    private static final String LAST_TYPE_THINKING = "thinking";
    private static final String LAST_TYPE_TOOLS = "tools";

    private final ObjectMapper objectMapper;
    private final OpenAiChatToAnthropicUsageConverter usageConverter;
    // 仅缓存最后一个 OpenAI 块，确保其可在流结束时携带最终 usage 转换。
    private String bufferedPayload;
    // 客户端展示 Claude usage，内部结算仍保留 OpenAI 原始 usage。
    private ObjectNode latestOpenAiUsage;
    private RelayUsageSnapshot latestOpenAiUsageSnapshot;
    private int estimatedPromptTokens;
    // Go 使用响应序号确定何时构造 message_start。
    private int sentResponseCount;
    // Claude 内容块索引和 OpenAI 并行工具调用索引分别维护。
    private int contentBlockIndex;
    private int toolCallBaseIndex;
    private int toolCallMaxIndexOffset;
    private String lastMessageType = LAST_TYPE_NONE;
    private String finishReason = "";
    private boolean done;

    public OpenAiChatToAnthropicStreamLineProcessor(ObjectMapper objectMapper,
                                                     OpenAiChatToAnthropicUsageConverter usageConverter) {
        this.objectMapper = objectMapper;
        this.usageConverter = usageConverter;
    }

    public void setEstimatedPromptTokens(int estimatedPromptTokens) {
        this.estimatedPromptTokens = Math.max(estimatedPromptTokens, 0);
    }

    @Override
    public RelayStreamProcessedLine process(String upstreamLine) {
        String payload = extractDataPayload(upstreamLine);
        if (payload == null || payload.isEmpty() || "[DONE]".equals(payload)) {
            return RelayStreamProcessedLine.suppress();
        }
        if (bufferedPayload == null) {
            // Go 在收到下一块前不写当前块，最后一块由流结束回调单独处理。
            bufferedPayload = payload;
            return RelayStreamProcessedLine.suppress();
        }
        RelayStreamProcessedLine processedLine = convertPayload(bufferedPayload, false);
        bufferedPayload = payload;
        return processedLine;
    }

    @Override
    public RelayStreamProcessedLine finish() {
        if (bufferedPayload == null || done) {
            return RelayStreamProcessedLine.suppress();
        }
        // 最后一块不会等到下一条 data，因此必须在读取结束时主动转换。
        RelayStreamProcessedLine processedLine = convertPayload(bufferedPayload, true);
        bufferedPayload = null;
        return processedLine;
    }

    private RelayStreamProcessedLine convertPayload(String payload, boolean finalizing) {
        ObjectNode openAiResponse = parseResponse(payload);
        ObjectNode currentUsage = readUsage(openAiResponse);
        if (currentUsage != null) {
            latestOpenAiUsage = currentUsage;
            latestOpenAiUsageSnapshot = usageConverter.extractOpenAiUsage(currentUsage);
        }
        sentResponseCount++;
        if (done) {
            return RelayStreamProcessedLine.suppress();
        }

        List<ObjectNode> claudeEvents = new ArrayList<>();
        if (sentResponseCount == 1) {
            // Claude 流必须以 message_start 开始，即使首块只有 assistant role。
            convertFirstResponse(openAiResponse, currentUsage, claudeEvents);
        } else {
            convertFollowingResponse(openAiResponse, currentUsage, finalizing, claudeEvents);
        }
        RelayUsageSnapshot usageSnapshot = currentUsage == null ? null : latestOpenAiUsageSnapshot;
        if (finalizing && usageSnapshot == null && latestOpenAiUsageSnapshot != null) {
            usageSnapshot = latestOpenAiUsageSnapshot;
        }
        if (sentResponseCount == 1 && usageSnapshot == null) {
            usageSnapshot = createEstimatedUsageSnapshot();
        }
        return buildProcessedLine(claudeEvents, usageSnapshot);
    }

    private void convertFirstResponse(ObjectNode openAiResponse,
                                      ObjectNode currentUsage,
                                      List<ObjectNode> claudeEvents) {
        claudeEvents.add(createMessageStartEvent(openAiResponse));
        JsonNode choice = firstChoice(openAiResponse);
        if (choice != null) {
            JsonNode delta = choice.path("delta");
            ArrayNode toolCalls = readToolCalls(delta);
            if (toolCalls != null && !toolCalls.isEmpty()) {
                lastMessageType = LAST_TYPE_TOOLS;
                toolCallBaseIndex = 0;
                toolCallMaxIndexOffset = 0;
                appendFirstToolCall(toolCalls.get(0), claudeEvents);
            }
            appendThinkingOrText(delta, claudeEvents);
            String responseFinishReason = readFinishReason(choice);
            if (!responseFinishReason.isBlank()) {
                finishReason = responseFinishReason;
                closeOpenBlocks(claudeEvents);
                ObjectNode usageForCompletion = currentUsage == null ? latestOpenAiUsage : currentUsage;
                appendCompletionEvents(usageForCompletion, claudeEvents);
                done = true;
            }
        }
    }

    private void convertFollowingResponse(ObjectNode openAiResponse,
                                          ObjectNode currentUsage,
                                          boolean finalizing,
                                          List<ObjectNode> claudeEvents) {
        JsonNode choice = firstChoice(openAiResponse);
        if (choice == null) {
            // 兼容 OpenAI 最后仅返回 usage、没有 choices 的流块。
            ObjectNode usageForCompletion = currentUsage == null ? latestOpenAiUsage : currentUsage;
            if (usageForCompletion != null) {
                closeOpenBlocks(claudeEvents);
                if (finishReason.isBlank()) {
                    finishReason = "stop";
                }
                appendCompletionEvents(usageForCompletion, claudeEvents);
                done = true;
            }
            return;
        }

        String responseFinishReason = readFinishReason(choice);
        boolean hasFinishReason = !responseFinishReason.isBlank();
        if (hasFinishReason) {
            finishReason = responseFinishReason;
        }

        JsonNode delta = choice.path("delta");
        ArrayNode toolCalls = readToolCalls(delta);
        if (toolCalls != null && !toolCalls.isEmpty()) {
            appendToolCalls(toolCalls, claudeEvents);
        } else {
            appendThinkingOrText(delta, claudeEvents);
        }

        if (hasFinishReason) {
            ObjectNode usageForCompletion = currentUsage == null ? latestOpenAiUsage : currentUsage;
            if (usageForCompletion == null && finalizing) {
                usageForCompletion = createEstimatedOpenAiUsage();
            }
            if (usageForCompletion != null) {
                closeOpenBlocks(claudeEvents);
                appendCompletionEvents(usageForCompletion, claudeEvents);
                done = true;
            }
        }
    }

    private void appendFirstToolCall(JsonNode toolCall, List<ObjectNode> claudeEvents) {
        appendToolCallStart(toolCall, 0, claudeEvents);
        appendToolCallArguments(toolCall, 0, claudeEvents);
    }

    private void appendToolCalls(ArrayNode toolCalls, List<ObjectNode> claudeEvents) {
        if (!LAST_TYPE_TOOLS.equals(lastMessageType)) {
            closeOpenBlocksAndAdvance(claudeEvents);
            toolCallBaseIndex = contentBlockIndex;
            toolCallMaxIndexOffset = 0;
        }
        lastMessageType = LAST_TYPE_TOOLS;
        // OpenAI index 可跳号；Claude 必须为每个并行工具块保留对应索引。
        int maxOffset = toolCallMaxIndexOffset;
        for (int position = 0; position < toolCalls.size(); position++) {
            JsonNode toolCall = toolCalls.get(position);
            int offset = readToolCallOffset(toolCall, position);
            maxOffset = Math.max(maxOffset, offset);
            int blockIndex = toolCallBaseIndex + offset;
            appendToolCallStart(toolCall, blockIndex, claudeEvents);
            appendToolCallArguments(toolCall, blockIndex, claudeEvents);
        }
        toolCallMaxIndexOffset = maxOffset;
        contentBlockIndex = toolCallBaseIndex + maxOffset;
    }

    private void appendToolCallStart(JsonNode toolCall, int blockIndex, List<ObjectNode> claudeEvents) {
        JsonNode function = toolCall.path("function");
        String toolName = function.path("name").asText();
        if (toolName.isBlank()) {
            // 后续增量通常只含 arguments，不能重复创建 tool_use 块。
            return;
        }
        ObjectNode event = createEvent("content_block_start");
        event.put("index", blockIndex);
        ObjectNode contentBlock = event.putObject("content_block");
        copyTextField(toolCall, contentBlock, "id");
        contentBlock.put("type", "tool_use");
        contentBlock.put("name", toolName);
        contentBlock.putObject("input");
        claudeEvents.add(event);
    }

    private void appendToolCallArguments(JsonNode toolCall, int blockIndex, List<ObjectNode> claudeEvents) {
        String arguments = toolCall.path("function").path("arguments").asText();
        if (arguments.isEmpty()) {
            return;
        }
        ObjectNode event = createEvent("content_block_delta");
        event.put("index", blockIndex);
        event.putObject("delta")
                .put("type", "input_json_delta")
                .put("partial_json", arguments);
        claudeEvents.add(event);
    }

    private void appendThinkingOrText(JsonNode delta, List<ObjectNode> claudeEvents) {
        // 与 Go 一致，优先读取 reasoning_content，缺失时兼容 reasoning。
        String reasoning = readReasoning(delta);
        String content = delta.path("content").asText();
        if (reasoning.isEmpty() && content.isEmpty()) {
            return;
        }
        if (!reasoning.isEmpty()) {
            if (!LAST_TYPE_THINKING.equals(lastMessageType)) {
                closeOpenBlocksAndAdvance(claudeEvents);
                appendContentBlockStart("thinking", contentBlockIndex, claudeEvents);
            }
            lastMessageType = LAST_TYPE_THINKING;
            appendContentBlockDelta("thinking_delta", "thinking", reasoning, contentBlockIndex, claudeEvents);
            return;
        }
        if (!LAST_TYPE_TEXT.equals(lastMessageType)) {
            closeOpenBlocksAndAdvance(claudeEvents);
            appendContentBlockStart("text", contentBlockIndex, claudeEvents);
        }
        lastMessageType = LAST_TYPE_TEXT;
        appendContentBlockDelta("text_delta", "text", content, contentBlockIndex, claudeEvents);
    }

    private void appendContentBlockStart(String contentType, int blockIndex, List<ObjectNode> claudeEvents) {
        ObjectNode event = createEvent("content_block_start");
        event.put("index", blockIndex);
        ObjectNode contentBlock = event.putObject("content_block");
        contentBlock.put("type", contentType);
        if ("thinking".equals(contentType)) {
            contentBlock.put("thinking", "");
        } else {
            contentBlock.put("text", "");
        }
        claudeEvents.add(event);
    }

    private void appendContentBlockDelta(String deltaType,
                                         String valueField,
                                         String value,
                                         int blockIndex,
                                         List<ObjectNode> claudeEvents) {
        ObjectNode event = createEvent("content_block_delta");
        event.put("index", blockIndex);
        event.putObject("delta").put("type", deltaType).put(valueField, value);
        claudeEvents.add(event);
    }

    private void closeOpenBlocksAndAdvance(List<ObjectNode> claudeEvents) {
        if (LAST_TYPE_NONE.equals(lastMessageType)) {
            return;
        }
        // 块类型切换前必须关闭旧块，避免 Anthropic 客户端收到类型不匹配的 delta。
        closeOpenBlocks(claudeEvents);
        if (LAST_TYPE_TOOLS.equals(lastMessageType)) {
            contentBlockIndex = toolCallBaseIndex + toolCallMaxIndexOffset + 1;
            toolCallBaseIndex = 0;
            toolCallMaxIndexOffset = 0;
        } else {
            contentBlockIndex++;
        }
        lastMessageType = LAST_TYPE_NONE;
    }

    private void closeOpenBlocks(List<ObjectNode> claudeEvents) {
        if (LAST_TYPE_TEXT.equals(lastMessageType) || LAST_TYPE_THINKING.equals(lastMessageType)) {
            claudeEvents.add(createContentBlockStopEvent(contentBlockIndex));
            return;
        }
        if (LAST_TYPE_TOOLS.equals(lastMessageType)) {
            // 并行 tool_use 都需要独立的 content_block_stop 事件。
            for (int offset = 0; offset <= toolCallMaxIndexOffset; offset++) {
                claudeEvents.add(createContentBlockStopEvent(toolCallBaseIndex + offset));
            }
        }
    }

    private void appendCompletionEvents(ObjectNode openAiUsage, List<ObjectNode> claudeEvents) {
        if (openAiUsage != null) {
            // 对外转换为 Claude usage，对内由 RelayUsageSnapshot 使用原始 OpenAI 语义结算。
            ObjectNode messageDelta = createEvent("message_delta");
            messageDelta.set("usage", usageConverter.convertToClaudeUsage(openAiUsage));
            messageDelta.putObject("delta").put("stop_reason", OpenAiChatStopReasonConverter.convert(finishReason));
            claudeEvents.add(messageDelta);
        }
        claudeEvents.add(createEvent("message_stop"));
    }

    private ObjectNode createMessageStartEvent(ObjectNode openAiResponse) {
        ObjectNode event = createEvent("message_start");
        ObjectNode message = event.putObject("message");
        copyTextField(openAiResponse, message, "id");
        copyTextField(openAiResponse, message, "model");
        message.put("type", "message");
        message.put("role", "assistant");
        message.putArray("content");
        message.set("usage", createMessageStartUsage());
        return event;
    }

    private ObjectNode createMessageStartUsage() {
        ObjectNode usage = objectMapper.createObjectNode();
        // message_start 使用预估输入，最终实际用量在 message_delta 中回填。
        usage.put("input_tokens", estimatedPromptTokens);
        usage.put("cache_creation_input_tokens", 0);
        usage.put("cache_read_input_tokens", 0);
        usage.put("output_tokens", 0);
        usage.put("claude_cache_creation_5_m_tokens", 0);
        usage.put("claude_cache_creation_1_h_tokens", 0);
        return usage;
    }

    private ObjectNode createEstimatedOpenAiUsage() {
        ObjectNode usage = objectMapper.createObjectNode();
        usage.put("prompt_tokens", estimatedPromptTokens);
        usage.put("completion_tokens", 0);
        usage.put("total_tokens", estimatedPromptTokens);
        return usage;
    }

    private RelayUsageSnapshot createEstimatedUsageSnapshot() {
        return usageConverter.extractOpenAiUsage(createEstimatedOpenAiUsage());
    }

    private RelayStreamProcessedLine buildProcessedLine(List<ObjectNode> claudeEvents,
                                                         RelayUsageSnapshot usageSnapshot) {
        if (claudeEvents.isEmpty()) {
            return RelayStreamProcessedLine.forward(null, usageSnapshot);
        }
        // 一个 OpenAI 块可能映射为多个 Claude SSE 事件，按事件边界连续写出。
        StringBuilder responseContent = new StringBuilder();
        for (ObjectNode event : claudeEvents) {
            String eventType = event.path("type").asText();
            responseContent.append("event: ").append(eventType).append('\n');
            responseContent.append("data: ").append(serialize(event)).append("\n\n");
        }
        return RelayStreamProcessedLine.forward(responseContent.toString(), usageSnapshot);
    }

    private ObjectNode parseResponse(String payload) {
        try {
            JsonNode response = objectMapper.readTree(payload);
            if (response instanceof ObjectNode objectNode) {
                return objectNode;
            }
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "OpenAI stream response is invalid");
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "OpenAI stream response is invalid");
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

    private ObjectNode readUsage(ObjectNode openAiResponse) {
        JsonNode usage = openAiResponse.get("usage");
        return usage instanceof ObjectNode objectNode ? objectNode : null;
    }

    private JsonNode firstChoice(ObjectNode openAiResponse) {
        JsonNode choices = openAiResponse.path("choices");
        return choices.isArray() && !choices.isEmpty() ? choices.get(0) : null;
    }

    private ArrayNode readToolCalls(JsonNode delta) {
        JsonNode toolCalls = delta.path("tool_calls");
        return toolCalls instanceof ArrayNode arrayNode ? arrayNode : null;
    }

    private int readToolCallOffset(JsonNode toolCall, int fallbackOffset) {
        JsonNode index = toolCall.get("index");
        return index != null && index.canConvertToInt() ? index.intValue() : fallbackOffset;
    }

    private String readReasoning(JsonNode delta) {
        JsonNode reasoningContent = delta.get("reasoning_content");
        if (reasoningContent != null && reasoningContent.isTextual()) {
            return reasoningContent.asText();
        }
        JsonNode reasoning = delta.get("reasoning");
        return reasoning != null && reasoning.isTextual() ? reasoning.asText() : "";
    }

    private String readFinishReason(JsonNode choice) {
        JsonNode reason = choice.get("finish_reason");
        return reason != null && reason.isTextual() ? reason.asText() : "";
    }

    private ObjectNode createEvent(String eventType) {
        ObjectNode event = objectMapper.createObjectNode();
        event.put("type", eventType);
        return event;
    }

    private ObjectNode createContentBlockStopEvent(int blockIndex) {
        ObjectNode event = createEvent("content_block_stop");
        event.put("index", blockIndex);
        return event;
    }

    private String serialize(ObjectNode event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Claude stream event cannot be serialized");
        }
    }

    private void copyTextField(JsonNode source, ObjectNode target, String fieldName) {
        JsonNode value = source.get(fieldName);
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            target.put(fieldName, value.asText());
        }
    }
}
