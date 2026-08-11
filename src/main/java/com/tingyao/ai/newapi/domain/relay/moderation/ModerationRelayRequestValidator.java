package com.tingyao.ai.newapi.domain.relay.moderation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.moderation.model.ValidatedModerationRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.moderation.ModerationRequest;
import java.io.IOException;
import org.springframework.stereotype.Service;

/** 校验 Go GetAndValidateTextRequest 在 Moderations 模式下的协议约束。 */
@Service
public class ModerationRelayRequestValidator {

    private static final String DEFAULT_MODEL = "text-moderation-stable";
    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;

    private final ObjectMapper objectMapper;
    private final OptionService optionService;

    public ModerationRelayRequestValidator(ObjectMapper objectMapper, OptionService optionService) {
        this.objectMapper = objectMapper;
        this.optionService = optionService;
    }

    public ValidatedModerationRelayRequest validate(StoredRequestBody storedRequestBody) {
        ObjectNode rootNode = parseRootNode(storedRequestBody);
        if (!rootNode.hasNonNull("model") || rootNode.path("model").asText().isBlank()) {
            rootNode.put("model", DEFAULT_MODEL);
        }
        try {
            ModerationRequest request = objectMapper.treeToValue(rootNode, ModerationRequest.class);
            if (request.getInput() == null || request.getInput().isNull()
                    || (request.getInput().isTextual() && request.getInput().asText().isEmpty())) {
                throw invalidInput();
            }
            return new ValidatedModerationRelayRequest(request, rootNode, new byte[0]);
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

    private ObjectNode parseRootNode(StoredRequestBody storedRequestBody) {
        try {
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (!(rootNode instanceof ObjectNode objectNode)) {
                throw invalidInput();
            }
            return objectNode;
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
