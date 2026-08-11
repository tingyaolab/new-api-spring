package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将 Claude Messages 非流式请求转换为 OpenAI Chat 请求。 */
@Component
public class AnthropicToOpenAiChatRequestConverter {

    private final ObjectMapper objectMapper;
    private final AnthropicSettingsResolver anthropicSettingsResolver;

    public AnthropicToOpenAiChatRequestConverter(ObjectMapper objectMapper,
                                                  AnthropicSettingsResolver anthropicSettingsResolver) {
        this.objectMapper = objectMapper;
        this.anthropicSettingsResolver = anthropicSettingsResolver;
    }

    public ObjectNode convert(RelayContext relayContext) {
        if (!(relayContext.getValidatedRequest().getRootNode() instanceof ObjectNode sourceRequest)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic request body is invalid");
        }
        ObjectNode claudeRequest = sourceRequest.deepCopy();
        applyDefaultMaxTokens(claudeRequest, relayContext.getUpstreamModel());

        ObjectNode openAiRequest = objectMapper.createObjectNode();
        copyRequestFields(claudeRequest, openAiRequest);
        convertTools(claudeRequest.path("tools"), openAiRequest);
        convertMessages(claudeRequest, openAiRequest);
        return openAiRequest;
    }

    private void applyDefaultMaxTokens(ObjectNode claudeRequest, String upstreamModel) {
        JsonNode maxTokensNode = claudeRequest.get("max_tokens");
        if (maxTokensNode == null || maxTokensNode.isNull() || maxTokensNode.asInt() == 0) {
            // Go 在模型映射后补默认值，预扣阶段仍使用入口的零值估算。
            claudeRequest.put("max_tokens", anthropicSettingsResolver.resolveDefaultMaxTokens(upstreamModel));
        }
    }

    private void copyRequestFields(ObjectNode claudeRequest, ObjectNode openAiRequest) {
        // 标量参数沿用 Go GeneralOpenAIRequest 的同名字段映射。
        copyField(claudeRequest, openAiRequest, "model");
        copyField(claudeRequest, openAiRequest, "max_tokens");
        copyField(claudeRequest, openAiRequest, "temperature");
        copyField(claudeRequest, openAiRequest, "top_p");
        copyField(claudeRequest, openAiRequest, "top_k");
        copyField(claudeRequest, openAiRequest, "stream");
        convertStopSequences(claudeRequest.path("stop_sequences"), openAiRequest);
    }

    private void convertStopSequences(JsonNode stopSequences, ObjectNode openAiRequest) {
        if (!stopSequences.isArray() || stopSequences.isEmpty()) {
            return;
        }
        if (stopSequences.size() == 1) {
            openAiRequest.set("stop", stopSequences.get(0).deepCopy());
            return;
        }
        openAiRequest.set("stop", stopSequences.deepCopy());
    }

    private void convertTools(JsonNode claudeTools, ObjectNode openAiRequest) {
        if (!claudeTools.isArray() || claudeTools.isEmpty()) {
            return;
        }
        ArrayNode openAiTools = openAiRequest.putArray("tools");
        for (JsonNode claudeTool : claudeTools) {
            if (!claudeTool.isObject()) {
                continue;
            }
            ObjectNode openAiTool = openAiTools.addObject();
            // Claude input_schema 对应 OpenAI function.parameters。
            openAiTool.put("type", "function");
            ObjectNode function = openAiTool.putObject("function");
            copyField(claudeTool, function, "name");
            copyField(claudeTool, function, "description");
            JsonNode inputSchema = claudeTool.get("input_schema");
            if (inputSchema != null && !inputSchema.isNull()) {
                function.set("parameters", inputSchema.deepCopy());
            }
        }
    }

    private void convertMessages(ObjectNode claudeRequest, ObjectNode openAiRequest) {
        ArrayNode openAiMessages = openAiRequest.putArray("messages");
        // OpenAI Chat 要求 system 作为独立的首条消息。
        appendSystemMessage(claudeRequest.get("system"), openAiMessages);
        Map<String, String> toolNames = collectToolNames(claudeRequest.path("messages"));
        for (JsonNode claudeMessage : claudeRequest.path("messages")) {
            convertMessage(claudeMessage, openAiMessages, toolNames);
        }
    }

    private void appendSystemMessage(JsonNode systemNode, ArrayNode openAiMessages) {
        if (systemNode == null || systemNode.isNull()) {
            return;
        }
        if (systemNode.isTextual()) {
            if (!systemNode.asText().isEmpty()) {
                appendStringMessage(openAiMessages, "system", systemNode.asText());
            }
            return;
        }
        if (!systemNode.isArray()) {
            return;
        }
        StringBuilder systemText = new StringBuilder();
        for (JsonNode systemBlock : systemNode) {
            JsonNode textNode = systemBlock.get("text");
            if (textNode != null && textNode.isTextual()) {
                systemText.append(textNode.asText());
            }
        }
        if (!systemText.isEmpty()) {
            // 非 OpenRouter 路径只保留文本并按 Go 行为顺序拼接。
            appendStringMessage(openAiMessages, "system", systemText.toString());
        }
    }

    private Map<String, String> collectToolNames(JsonNode claudeMessages) {
        Map<String, String> toolNames = new HashMap<>();
        if (!claudeMessages.isArray()) {
            return toolNames;
        }
        for (JsonNode claudeMessage : claudeMessages) {
            JsonNode contentNode = claudeMessage.get("content");
            if (!contentNode.isArray()) {
                continue;
            }
            for (JsonNode contentBlock : contentNode) {
                if (!"tool_use".equals(contentBlock.path("type").asText())) {
                    continue;
                }
                String toolUseId = contentBlock.path("id").asText();
                String toolName = contentBlock.path("name").asText();
                if (!toolUseId.isBlank() && !toolName.isBlank()) {
                    // tool_result 未携带 name 时需要通过 tool_use_id 反查。
                    toolNames.put(toolUseId, toolName);
                }
            }
        }
        return toolNames;
    }

    private void convertMessage(JsonNode claudeMessage,
                                ArrayNode openAiMessages,
                                Map<String, String> toolNames) {
        if (!claudeMessage.isObject()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic message is invalid");
        }
        String role = claudeMessage.path("role").asText();
        JsonNode contentNode = claudeMessage.get("content");
        if (contentNode == null || contentNode.isNull()) {
            return;
        }
        if (contentNode.isTextual()) {
            if (!contentNode.asText().isEmpty()) {
                appendStringMessage(openAiMessages, role, contentNode.asText());
            }
            return;
        }
        if (!contentNode.isArray()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic message content is invalid");
        }

        ArrayNode mediaContent = objectMapper.createArrayNode();
        ArrayNode toolCalls = objectMapper.createArrayNode();
        for (JsonNode contentBlock : contentNode) {
            convertContentBlock(contentBlock, mediaContent, toolCalls, openAiMessages, toolNames);
        }
        appendConvertedMessage(role, mediaContent, toolCalls, openAiMessages);
    }

    private void convertContentBlock(JsonNode contentBlock,
                                     ArrayNode mediaContent,
                                     ArrayNode toolCalls,
                                     ArrayNode openAiMessages,
                                     Map<String, String> toolNames) {
        String contentType = contentBlock.path("type").asText();
        switch (contentType) {
            case "text", "input_text" -> appendTextContent(contentBlock, mediaContent);
            case "image" -> appendImageContent(contentBlock, mediaContent);
            case "tool_use" -> appendToolCall(contentBlock, toolCalls);
            case "tool_result" -> appendToolResult(contentBlock, openAiMessages, toolNames);
            default -> {
                // Go 的 Chat Completions 转换器忽略当前路径未支持的 Claude 内容块。
            }
        }
    }

    private void appendTextContent(JsonNode contentBlock, ArrayNode mediaContent) {
        JsonNode textNode = contentBlock.get("text");
        if (textNode == null || !textNode.isTextual()) {
            return;
        }
        ObjectNode textContent = mediaContent.addObject();
        textContent.put("type", "text");
        textContent.put("text", textNode.asText());
    }

    private void appendImageContent(JsonNode contentBlock, ArrayNode mediaContent) {
        JsonNode sourceNode = contentBlock.path("source");
        String mediaType = sourceNode.path("media_type").asText();
        String imageData = sourceNode.path("data").asText();
        // Claude base64 图片在 Chat Completions 中使用 data URL 表示。
        ObjectNode imageContent = mediaContent.addObject();
        imageContent.put("type", "image_url");
        imageContent.putObject("image_url").put("url", "data:" + mediaType + ";base64," + imageData);
    }

    private void appendToolCall(JsonNode contentBlock, ArrayNode toolCalls) {
        ObjectNode toolCall = toolCalls.addObject();
        copyField(contentBlock, toolCall, "id");
        toolCall.put("type", "function");
        ObjectNode function = toolCall.putObject("function");
        copyField(contentBlock, function, "name");
        // OpenAI function.arguments 是 JSON 字符串，而非结构化对象。
        function.put("arguments", serializeJson(contentBlock.get("input")));
    }

    private void appendToolResult(JsonNode contentBlock,
                                  ArrayNode openAiMessages,
                                  Map<String, String> toolNames) {
        ObjectNode toolMessage = openAiMessages.addObject();
        // 工具结果必须拆为独立的 OpenAI tool 角色消息。
        toolMessage.put("role", "tool");
        String toolUseId = contentBlock.path("tool_use_id").asText();
        if (!toolUseId.isBlank()) {
            toolMessage.put("tool_call_id", toolUseId);
        }
        String toolName = contentBlock.path("name").asText();
        if (toolName.isBlank()) {
            toolName = toolNames.getOrDefault(toolUseId, "");
        }
        if (!toolName.isBlank()) {
            toolMessage.put("name", toolName);
        }
        JsonNode contentNode = contentBlock.get("content");
        if (contentNode != null && contentNode.isTextual()) {
            toolMessage.put("content", contentNode.asText());
            return;
        }
        toolMessage.put("content", serializeJson(contentNode == null ? objectMapper.createArrayNode() : contentNode));
    }

    private void appendConvertedMessage(String role,
                                        ArrayNode mediaContent,
                                        ArrayNode toolCalls,
                                        ArrayNode openAiMessages) {
        if (mediaContent.isEmpty() && toolCalls.isEmpty()) {
            return;
        }
        ObjectNode openAiMessage = openAiMessages.addObject();
        openAiMessage.put("role", role);
        if (!toolCalls.isEmpty()) {
            // Go 在同一消息含 tool_use 时仅输出 tool_calls，不混入媒体内容。
            openAiMessage.set("tool_calls", toolCalls);
            return;
        }
        openAiMessage.set("content", mediaContent);
    }

    private void appendStringMessage(ArrayNode openAiMessages, String role, String content) {
        ObjectNode message = openAiMessages.addObject();
        message.put("role", role);
        message.put("content", content);
    }

    private String serializeJson(JsonNode jsonNode) {
        try {
            return objectMapper.writeValueAsString(jsonNode);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic request conversion failed");
        }
    }

    private void copyField(JsonNode source, ObjectNode target, String fieldName) {
        JsonNode fieldValue = source.get(fieldName);
        if (fieldValue != null && !fieldValue.isNull()) {
            target.set(fieldName, fieldValue.deepCopy());
        }
    }
}
