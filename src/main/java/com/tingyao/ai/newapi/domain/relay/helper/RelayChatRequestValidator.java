package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

@Service
public class RelayChatRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final String OPTION_MAX_TOKENS_LIMIT = "MaxTokensLimit";

    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;
    private static final int DEFAULT_MAX_TOKENS_LIMIT = 32768;

    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "model",
            "messages",
            "stream",
            "stream_options",
            "temperature",
            "top_p",
            "max_tokens",
            "max_completion_tokens",
            "n",
            "stop",
            "presence_penalty",
            "frequency_penalty",
            "seed",
            "user",
            "response_format",
            "tools",
            "tool_choice",
            "web_search_options",
            "reasoning_effort",
            "enable_thinking",
            "enable_search",
            "chat_template_kwargs",
            "vl_high_resolution_images"
    );

    private static final Set<String> REJECTED_FIELDS = Set.of(
            "logprobs",
            "top_logprobs",
            "logit_bias"
    );

    private static final Set<String> ALLOWED_MESSAGE_ROLES = Set.of("system", "user", "assistant", "tool", "developer");

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public RelayChatRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedRelayChatRequest validate(StoredRequestBody storedRequestBody) {
        return validate(storedRequestBody, false);
    }

    /** 校验 Playground 请求；仅该入口允许使用 group 指定渠道分组。 */
    public ValidatedRelayChatRequest validatePlayground(StoredRequestBody storedRequestBody) {
        return validate(storedRequestBody, true);
    }

    private ValidatedRelayChatRequest validate(StoredRequestBody storedRequestBody, boolean playgroundRequest) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        validateRootNode(rootNode, playgroundRequest);

        RelayChatCompletionRequest request = convertToRequest(rootNode);
        validateRequest(request, rootNode, playgroundRequest);
        return new ValidatedRelayChatRequest(request, rootNode, new byte[0]);
    }

    public long resolveMaxRequestBodyBytes() {
        long maxRequestBodyMb = optionService.getValue(OPTION_MAX_REQUEST_BODY_MB)
                .map(this::parseLong)
                .filter(value -> value > 0)
                .orElse(DEFAULT_MAX_REQUEST_BODY_MB);
        return maxRequestBodyMb * 1024 * 1024;
    }

    private JsonNode parseRootNode(StoredRequestBody storedRequestBody) {
        try {
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (rootNode == null || !rootNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body must be a JSON object");
            }
            return rootNode;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body is not valid JSON");
        }
    }

    private void validateRootNode(JsonNode rootNode, boolean playgroundRequest) {
        Iterator<String> fieldNames = rootNode.fieldNames();
        while (fieldNames.hasNext()) {
            String fieldName = fieldNames.next();
            if (REJECTED_FIELDS.contains(fieldName)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " is not supported in Phase 1");
            }
            // Phase 1 rejects unknown fields early to avoid unsafe "best effort" passthrough.
            if (!ALLOWED_FIELDS.contains(fieldName) && !(playgroundRequest && "group".equals(fieldName))) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported field: " + fieldName);
            }
        }
    }

    private RelayChatCompletionRequest convertToRequest(JsonNode rootNode) {
        try {
            return objectMapper.treeToValue(rootNode, RelayChatCompletionRequest.class);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Failed to parse relay request");
        }
    }

    private void validateRequest(RelayChatCompletionRequest request, JsonNode rootNode, boolean playgroundRequest) {
        validateModel(request.getModel());
        validateMessages(request.getMessages());
        validateBoolean(rootNode, "stream");
        validateStreamOptions(rootNode);
        validateTokenLimit(request.getMaxTokens(), "max_tokens");
        validateTokenLimit(request.getMaxCompletionTokens(), "max_completion_tokens");
        if (playgroundRequest) {
            validateOptionalString(rootNode, "group");
        }
    }

    private void validateModel(String model) {
        if (model == null || model.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "model is required");
        }
    }

    private void validateMessages(List<RelayChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "messages is required");
        }

        for (RelayChatMessage message : messages) {
            if (message.getRole() == null || message.getRole().isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "message role is required");
            }
            if (!ALLOWED_MESSAGE_ROLES.contains(message.getRole())) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported message role: " + message.getRole());
            }
            if (message.getContent() == null || message.getContent().isNull()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "message content is required");
            }
            if (!message.getContent().isTextual() && !message.getContent().isArray()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "message content must be string or array");
            }
        }
    }

    private void validateBoolean(JsonNode rootNode, String fieldName) {
        JsonNode fieldNode = rootNode.get(fieldName);
        if (fieldNode != null && !fieldNode.isBoolean()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must be a boolean");
        }
    }

    private void validateOptionalString(JsonNode rootNode, String fieldName) {
        JsonNode fieldNode = rootNode.get(fieldName);
        if (fieldNode != null && !fieldNode.isNull() && !fieldNode.isTextual()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must be a string");
        }
    }

    private void validateStreamOptions(JsonNode rootNode) {
        JsonNode streamOptionsNode = rootNode.get("stream_options");
        if (streamOptionsNode == null) {
            return;
        }
        if (!streamOptionsNode.isObject()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "stream_options must be an object");
        }
        if (streamOptionsNode.size() != 1 || !streamOptionsNode.has("include_usage")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "stream_options only supports include_usage");
        }
        JsonNode includeUsageNode = streamOptionsNode.get("include_usage");
        if (!includeUsageNode.isBoolean() || !includeUsageNode.booleanValue()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "stream_options.include_usage must be true");
        }
    }

    private void validateTokenLimit(Integer value, String fieldName) {
        if (value == null) {
            return;
        }
        if (value < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must be greater than or equal to 0");
        }

        int maxTokensLimit = optionService.getValue(OPTION_MAX_TOKENS_LIMIT)
                .map(this::parseInteger)
                .filter(limit -> limit > 0)
                .orElse(DEFAULT_MAX_TOKENS_LIMIT);
        if (value > maxTokensLimit) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " exceeds MaxTokensLimit");
        }
    }

    private int parseInteger(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_MAX_TOKENS_LIMIT;
        }
    }

    private long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_MAX_REQUEST_BODY_MB;
        }
    }
}
