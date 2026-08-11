package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.responses.ResponsesRequest;
import java.io.IOException;
import org.springframework.stereotype.Service;

/** 校验 Go GetAndValidateResponsesRequest 定义的请求边界。 */
@Service
public class ResponsesRelayRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;
    private static final int MAX_OUTPUT_TOKENS_LIMIT = Integer.MAX_VALUE / 2;

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public ResponsesRelayRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedResponsesRelayRequest validate(StoredRequestBody storedRequestBody) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        ResponsesRequest request = convertToRequest(rootNode);
        if (request.getModel() == null || request.getModel().isBlank() || request.getInput() == null || request.getInput().isNull()) {
            throw invalidInput();
        }
        validateMaxOutputTokens(request.getMaxOutputTokens());
        return new ValidatedResponsesRelayRequest(request, rootNode, new byte[0]);
    }

    public long resolveMaxRequestBodyBytes() {
        long maxRequestBodyMb = optionService.getValue(OPTION_MAX_REQUEST_BODY_MB)
                .map(this::parseLong).filter(value -> value > 0).orElse(DEFAULT_MAX_REQUEST_BODY_MB);
        return maxRequestBodyMb * 1024 * 1024;
    }

    private JsonNode parseRootNode(StoredRequestBody storedRequestBody) {
        try {
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (rootNode == null || !rootNode.isObject()) {
                throw invalidInput();
            }
            return rootNode;
        } catch (IOException exception) {
            throw invalidInput();
        }
    }

    private ResponsesRequest convertToRequest(JsonNode rootNode) {
        try {
            return objectMapper.treeToValue(rootNode, ResponsesRequest.class);
        } catch (Exception exception) {
            throw invalidInput();
        }
    }

    private void validateMaxOutputTokens(JsonNode value) {
        if (value == null || value.isNull()) {
            return;
        }
        if (!value.canConvertToInt() || !value.isIntegralNumber() || value.intValue() < 0
                || value.intValue() > MAX_OUTPUT_TOKENS_LIMIT) {
            throw invalidInput();
        }
    }

    private long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_MAX_REQUEST_BODY_MB;
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
