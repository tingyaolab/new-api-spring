package com.tingyao.ai.newapi.domain.relay.completions;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.completions.model.ValidatedCompletionsRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.RelayCompletionsRequest;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;
import org.springframework.stereotype.Service;

/** 校验 OpenAI 旧版 Completions 请求，不接受 Chat 的 messages 语义。 */
@Service
public class CompletionsRelayRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final String OPTION_MAX_TOKENS_LIMIT = "MaxTokensLimit";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;
    private static final int DEFAULT_MAX_TOKENS_LIMIT = 32768;
    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "model", "prompt", "suffix", "max_tokens", "max_completion_tokens", "temperature", "top_p",
            "n", "stream", "stream_options", "logprobs", "echo", "stop", "presence_penalty",
            "frequency_penalty", "best_of", "logit_bias", "user", "seed"
    );

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public CompletionsRelayRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedCompletionsRelayRequest validate(StoredRequestBody storedRequestBody) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        validateFields(rootNode);
        RelayCompletionsRequest request = convertToRequest(rootNode);
        validateRequest(request, rootNode);
        return new ValidatedCompletionsRelayRequest(request, rootNode, new byte[0]);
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
                throw invalidRequest();
            }
            return rootNode;
        } catch (IOException exception) {
            throw invalidRequest();
        }
    }

    private void validateFields(JsonNode rootNode) {
        Iterator<String> fieldNames = rootNode.fieldNames();
        while (fieldNames.hasNext()) {
            if (!ALLOWED_FIELDS.contains(fieldNames.next())) {
                throw invalidRequest();
            }
        }
    }

    private RelayCompletionsRequest convertToRequest(JsonNode rootNode) {
        try {
            return objectMapper.treeToValue(rootNode, RelayCompletionsRequest.class);
        } catch (JsonProcessingException exception) {
            throw invalidRequest();
        }
    }

    private void validateRequest(RelayCompletionsRequest request, JsonNode rootNode) {
        if (request.getModel() == null || request.getModel().isBlank()) {
            throw invalidRequest();
        }
        validatePrompt(request.getPrompt());
        validateBoolean(rootNode, "stream");
        validateStreamOptions(rootNode.get("stream_options"));
        validateTokenLimit(request.getMaxTokens());
        validateTokenLimit(request.getMaxCompletionTokens());
    }

    private void validatePrompt(JsonNode promptNode) {
        if (promptNode == null || promptNode.isNull()) {
            throw invalidRequest();
        }
        if (!promptNode.isTextual() && !promptNode.isArray()) {
            throw invalidRequest();
        }
        if (promptNode.isTextual() && promptNode.asText().isEmpty()) {
            throw invalidRequest();
        }
    }

    private void validateBoolean(JsonNode rootNode, String fieldName) {
        JsonNode fieldNode = rootNode.get(fieldName);
        if (fieldNode != null && !fieldNode.isBoolean()) {
            throw invalidRequest();
        }
    }

    private void validateStreamOptions(JsonNode streamOptionsNode) {
        if (streamOptionsNode == null || streamOptionsNode.isNull()) {
            return;
        }
        if (!streamOptionsNode.isObject()) {
            throw invalidRequest();
        }
        JsonNode includeUsageNode = streamOptionsNode.get("include_usage");
        if (includeUsageNode != null && !includeUsageNode.isBoolean()) {
            throw invalidRequest();
        }
    }

    private void validateTokenLimit(Integer value) {
        if (value == null) {
            return;
        }
        int maxTokensLimit = optionService.getValue(OPTION_MAX_TOKENS_LIMIT)
                .map(this::parseInteger)
                .filter(limit -> limit > 0)
                .orElse(DEFAULT_MAX_TOKENS_LIMIT);
        if (value < 0 || value > maxTokensLimit) {
            throw invalidRequest();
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

    private I18nBusinessException invalidRequest() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
    }
}
