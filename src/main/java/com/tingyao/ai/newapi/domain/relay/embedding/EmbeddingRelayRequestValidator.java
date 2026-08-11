package com.tingyao.ai.newapi.domain.relay.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.embedding.EmbeddingRequest;
import java.io.IOException;
import org.springframework.stereotype.Service;

/** 解析并校验 OpenAI Embeddings 请求的最小协议约束。 */
@Service
public class EmbeddingRelayRequestValidator {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public EmbeddingRelayRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedEmbeddingRelayRequest validate(StoredRequestBody storedRequestBody) {
        JsonNode rootNode = parseRootNode(storedRequestBody);
        EmbeddingRequest request = convertToRequest(rootNode);
        // Go 的 GetAndValidateEmbeddingRequest 仅强制 input 存在，model 由后续选路处理。
        if (request.getInput() == null || request.getInput().isNull()) {
            throw invalidInput();
        }
        return new ValidatedEmbeddingRelayRequest(request, rootNode, new byte[0]);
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
                throw invalidInput();
            }
            return rootNode;
        } catch (IOException exception) {
            throw invalidInput();
        }
    }

    private EmbeddingRequest convertToRequest(JsonNode rootNode) {
        try {
            return objectMapper.treeToValue(rootNode, EmbeddingRequest.class);
        } catch (Exception exception) {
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
