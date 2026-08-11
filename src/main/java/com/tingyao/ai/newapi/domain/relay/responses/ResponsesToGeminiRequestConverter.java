package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToGeminiRequestConverter;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

/** 通过 OpenAI Chat 中间语义把 Responses 请求转换为 Gemini GenerateContent 请求。 */
@Component
public class ResponsesToGeminiRequestConverter {

    private final ObjectMapper objectMapper;
    private final OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter;

    public ResponsesToGeminiRequestConverter(ObjectMapper objectMapper,
                                             OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter) {
        this.objectMapper = objectMapper;
        this.openAiChatToGeminiRequestConverter = openAiChatToGeminiRequestConverter;
    }

    public ObjectNode convert(RelayContext relayContext, ValidatedResponsesRelayRequest request) {
        ObjectNode chatRequest = objectMapper.createObjectNode();
        chatRequest.put("model", request.getRequest().getModel());
        copyField(request.getRootNode(), chatRequest, "temperature");
        copyField(request.getRootNode(), chatRequest, "top_p");
        copyField(request.getRootNode(), chatRequest, "tools");
        copyField(request.getRootNode(), chatRequest, "tool_choice");
        JsonNode maxOutputTokens = request.getRootNode().get("max_output_tokens");
        if (maxOutputTokens != null) {
            chatRequest.set("max_tokens", maxOutputTokens.deepCopy());
        }
        ArrayNode messages = chatRequest.putArray("messages");
        appendInstructions(request.getRootNode().get("instructions"), messages);
        appendInput(request.getRequest().getInput(), messages);
        if (messages.isEmpty()) {
            throw invalidInput();
        }
        return openAiChatToGeminiRequestConverter.convert(relayContext, chatRequest);
    }

    private void appendInstructions(JsonNode instructions, ArrayNode messages) {
        if (instructions != null && instructions.isTextual() && !instructions.asText().isBlank()) {
            messages.addObject().put("role", "system").put("content", instructions.asText());
        }
    }

    private void appendInput(JsonNode input, ArrayNode messages) {
        if (input.isTextual()) {
            messages.addObject().put("role", "user").put("content", input.asText());
            return;
        }
        if (!input.isArray()) {
            throw invalidInput();
        }
        for (JsonNode item : input) {
            appendInputItem(item, messages);
        }
    }

    private void appendInputItem(JsonNode item, ArrayNode messages) {
        if (item.isTextual()) {
            messages.addObject().put("role", "user").put("content", item.asText());
            return;
        }
        if (!item.isObject()) {
            throw invalidInput();
        }
        String type = item.path("type").asText("message");
        if ("function_call".equals(type)) {
            appendFunctionCall(item, messages);
            return;
        }
        if ("function_call_output".equals(type)) {
            appendFunctionCallOutput(item, messages);
            return;
        }
        ObjectNode message = messages.addObject();
        String role = item.path("role").asText("user");
        message.put("role", "developer".equals(role) ? "system" : role);
        message.set("content", normalizeContent(item.get("content")));
    }

    private void appendFunctionCall(JsonNode item, ArrayNode messages) {
        ObjectNode message = messages.addObject().put("role", "assistant");
        ArrayNode toolCalls = message.putArray("tool_calls");
        ObjectNode toolCall = toolCalls.addObject();
        toolCall.put("id", item.path("call_id").asText());
        toolCall.put("type", "function");
        ObjectNode function = toolCall.putObject("function");
        function.put("name", item.path("name").asText());
        JsonNode arguments = item.get("arguments");
        function.put("arguments", arguments == null ? "{}" : arguments.isTextual() ? arguments.asText() : arguments.toString());
    }

    private void appendFunctionCallOutput(JsonNode item, ArrayNode messages) {
        ObjectNode message = messages.addObject().put("role", "tool");
        message.put("tool_call_id", item.path("call_id").asText());
        JsonNode output = item.get("output");
        message.put("content", output == null ? "" : output.isTextual() ? output.asText() : output.toString());
    }

    private JsonNode normalizeContent(JsonNode content) {
        if (content == null || content.isNull()) {
            return objectMapper.getNodeFactory().textNode("");
        }
        if (content.isTextual()) {
            return content.deepCopy();
        }
        if (!content.isArray()) {
            throw invalidInput();
        }
        ArrayNode parts = objectMapper.createArrayNode();
        for (JsonNode part : content) {
            if ("input_text".equals(part.path("type").asText())) {
                parts.addObject().put("type", "text").put("text", part.path("text").asText());
            } else if ("input_image".equals(part.path("type").asText())) {
                ObjectNode image = parts.addObject().put("type", "image_url");
                image.putObject("image_url").put("url", part.path("image_url").asText());
            }
        }
        return parts;
    }

    private void copyField(JsonNode source, ObjectNode target, String fieldName) {
        JsonNode value = source.get(fieldName);
        if (value != null) {
            target.set(fieldName, value.deepCopy());
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
