package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** 将 Anthropic Messages 请求校验为可复用 Relay 账务与选路的请求上下文。 */
@Service
public class AnthropicMessageRequestValidator {

    private static final int MAX_TOKENS_LIMIT = Integer.MAX_VALUE / 2;

    private final ObjectMapper objectMapper;

    public AnthropicMessageRequestValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ValidatedRelayChatRequest validate(StoredRequestBody storedRequestBody) {
        // 原始节点后续会直接转发给 Anthropic，不能先映射为 OpenAI DTO。
        ObjectNode rootNode = parseRootNode(storedRequestBody);
        String model = readModel(rootNode);
        validateMessages(rootNode.path("messages"));
        int maxTokens = resolveMaxTokens(rootNode);
        validateMaxTokens(rootNode.get("max_tokens_to_sample"));
        validateStream(rootNode);

        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel(model);
        request.setMaxTokens(maxTokens);
        request.setStream(rootNode.path("stream").asBoolean(false));
        request.setMessages(convertMessages(rootNode));
        return new ValidatedRelayChatRequest(request, rootNode, new byte[0]);
    }

    private ObjectNode parseRootNode(StoredRequestBody storedRequestBody) {
        try {
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (!(rootNode instanceof ObjectNode objectNode)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body must be a JSON object");
            }
            return objectNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body is not valid JSON");
        }
    }

    private String readModel(ObjectNode rootNode) {
        JsonNode modelNode = rootNode.get("model");
        if (modelNode == null || !modelNode.isTextual() || modelNode.asText().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "model is required");
        }
        return modelNode.asText().trim();
    }

    private void validateMessages(JsonNode messagesNode) {
        if (!messagesNode.isArray() || messagesNode.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "messages is required");
        }
        for (JsonNode messageNode : messagesNode) {
            if (!messageNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "message must be an object");
            }
            JsonNode roleNode = messageNode.get("role");
            if (roleNode == null || !roleNode.isTextual()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "message role is required");
            }
        }
    }

    private int resolveMaxTokens(ObjectNode rootNode) {
        JsonNode maxTokensNode = rootNode.get("max_tokens");
        if (maxTokensNode == null || maxTokensNode.isNull()) {
            // Go 在渠道模型映射后补默认值；此处保留零值供预扣估算使用。
            return 0;
        }
        validateMaxTokens(maxTokensNode);
        return maxTokensNode.asInt();
    }

    private void validateMaxTokens(JsonNode maxTokensNode) {
        if (maxTokensNode == null || maxTokensNode.isNull()) {
            return;
        }
        if (!maxTokensNode.isIntegralNumber() || !maxTokensNode.canConvertToInt()
                || maxTokensNode.asInt() < 0 || maxTokensNode.asInt() > MAX_TOKENS_LIMIT) {
            // 此上限与 Go maxTokensLimit 一致，防止预扣额度计算溢出。
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "max_tokens is invalid");
        }
    }

    private void validateStream(ObjectNode rootNode) {
        JsonNode streamNode = rootNode.get("stream");
        if (streamNode != null && !streamNode.isBoolean()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "stream must be a boolean");
        }
    }

    private List<RelayChatMessage> convertMessages(ObjectNode rootNode) {
        List<RelayChatMessage> messages = new ArrayList<>();
        appendSystemMessage(rootNode.get("system"), messages);
        for (JsonNode messageNode : rootNode.path("messages")) {
            RelayChatMessage message = new RelayChatMessage();
            message.setRole(messageNode.path("role").asText(""));
            message.setContent(messageNode.get("content"));
            messages.add(message);
        }
        return messages;
    }

    private void appendSystemMessage(JsonNode systemNode, List<RelayChatMessage> messages) {
        if (systemNode == null || systemNode.isNull()) {
            return;
        }
        // system 也参与提示词估算，但保持原始结构由 Anthropic 适配器直接转发。
        RelayChatMessage systemMessage = new RelayChatMessage();
        systemMessage.setRole("system");
        systemMessage.setContent(systemNode);
        messages.add(systemMessage);
    }
}
