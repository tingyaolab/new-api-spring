package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesCompactionRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.responses.ResponsesCompactionRequest;
import java.io.IOException;
import org.springframework.stereotype.Service;

/** 校验 Go GetAndValidateResponsesCompactionRequest 定义的最小约束。 */
@Service
public class ResponsesCompactionRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public ResponsesCompactionRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedResponsesCompactionRequest validate(StoredRequestBody storedRequestBody) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        try {
            ResponsesCompactionRequest request = objectMapper.treeToValue(rootNode, ResponsesCompactionRequest.class);
            if (request.getModel() == null || request.getModel().isBlank()) {
                throw invalidInput();
            }
            return new ValidatedResponsesCompactionRequest(request, rootNode, new byte[0]);
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalidInput();
        }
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
