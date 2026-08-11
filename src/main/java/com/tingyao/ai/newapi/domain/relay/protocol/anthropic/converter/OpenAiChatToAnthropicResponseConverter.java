package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import org.springframework.stereotype.Component;

/** 将 OpenAI Chat 非流式响应转换为 Claude Messages 响应。 */
@Component
public class OpenAiChatToAnthropicResponseConverter {

    private final ObjectMapper objectMapper;
    private final OpenAiChatToAnthropicUsageConverter usageConverter;

    public OpenAiChatToAnthropicResponseConverter(ObjectMapper objectMapper,
                                                   OpenAiChatToAnthropicUsageConverter usageConverter) {
        this.objectMapper = objectMapper;
        this.usageConverter = usageConverter;
    }

    public RelayHttpResponse convert(RelayHttpResponse upstreamResponse) {
        try {
            JsonNode rootNode = objectMapper.readTree(upstreamResponse.getBody());
            if (!(rootNode instanceof ObjectNode openAiResponse)) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "OpenAI upstream response is invalid");
            }
            ObjectNode claudeResponse = buildClaudeResponse(openAiResponse);
            // 对外返回 Claude 结构，结算仍读取转换前的 OpenAI 响应体。
            return new RelayHttpResponse(
                    upstreamResponse.getStatusCode(),
                    upstreamResponse.getHeaders(),
                    objectMapper.writeValueAsString(claudeResponse),
                    null,
                    upstreamResponse.getUsageBody(),
                    upstreamResponse.getUpstreamRequestId()
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "OpenAI upstream response conversion failed");
        }
    }

    private ObjectNode buildClaudeResponse(ObjectNode openAiResponse) {
        ObjectNode claudeResponse = objectMapper.createObjectNode();
        copyTextField(openAiResponse, claudeResponse, "id");
        claudeResponse.put("type", "message");
        claudeResponse.put("role", "assistant");
        copyTextField(openAiResponse, claudeResponse, "model");

        ArrayNode content = objectMapper.createArrayNode();
        String stopReason = convertChoices(openAiResponse.path("choices"), content);
        if (!content.isEmpty()) {
            claudeResponse.set("content", content);
        }
        if (!stopReason.isBlank()) {
            claudeResponse.put("stop_reason", stopReason);
        }
        claudeResponse.set("usage", usageConverter.convertToClaudeUsage(openAiResponse.path("usage")));
        return claudeResponse;
    }

    private String convertChoices(JsonNode choicesNode, ArrayNode content) {
        String stopReason = "";
        if (!choicesNode.isArray()) {
            return stopReason;
        }
        for (JsonNode choiceNode : choicesNode) {
            stopReason = OpenAiChatStopReasonConverter.convert(choiceNode.path("finish_reason").asText());
            JsonNode messageNode = choiceNode.path("message");
            JsonNode toolCalls = messageNode.path("tool_calls");
            String textContent = messageNode.path("content").asText();
            // 无工具调用时，即使文本为空也要生成 Claude text 内容块。
            if (!textContent.isEmpty() || !toolCalls.isArray() || toolCalls.isEmpty()) {
                content.addObject().put("type", "text").put("text", textContent);
            }
            appendToolUses(toolCalls, content);
        }
        return stopReason;
    }

    private void appendToolUses(JsonNode toolCalls, ArrayNode content) {
        if (!toolCalls.isArray()) {
            return;
        }
        for (JsonNode toolCall : toolCalls) {
            ObjectNode toolUse = content.addObject();
            // Chat Completions function 调用还原为 Claude tool_use 内容块。
            toolUse.put("type", "tool_use");
            copyTextField(toolCall, toolUse, "id");
            JsonNode functionNode = toolCall.path("function");
            copyTextField(functionNode, toolUse, "name");
            toolUse.set("input", parseToolArguments(functionNode.path("arguments").asText()));
        }
    }

    private JsonNode parseToolArguments(String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode input = objectMapper.readTree(arguments);
            return input != null && input.isObject() ? input : objectMapper.createObjectNode();
        } catch (Exception exception) {
            // Go 对不合法 arguments 回退为空对象，不能中断整条响应。
            return objectMapper.createObjectNode();
        }
    }

    private void copyTextField(JsonNode source, ObjectNode target, String fieldName) {
        JsonNode value = source.get(fieldName);
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            target.put(fieldName, value.asText());
        }
    }
}
