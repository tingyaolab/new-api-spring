package com.tingyao.ai.newapi.domain.relay.rerank;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.rerank.model.ValidatedRerankRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.rerank.RerankRequest;
import java.io.IOException;
import org.springframework.stereotype.Service;

/** 校验 Go GetAndValidateRerankRequest 的最小协议约束。 */
@Service
public class RerankRelayRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public RerankRelayRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedRerankRelayRequest validate(StoredRequestBody storedRequestBody) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        try {
            RerankRequest request = objectMapper.treeToValue(rootNode, RerankRequest.class);
            if (request.getQuery() == null || request.getQuery().isEmpty()
                    || request.getDocuments() == null || !request.getDocuments().isArray() || request.getDocuments().isEmpty()) {
                throw invalidInput();
            }
            return new ValidatedRerankRelayRequest(request, rootNode, new byte[0]);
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
