package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
@Component
public class AudioRelayRequestValidator {

    private static final String DEFAULT_RESPONSE_FORMAT = "json";

    private final ObjectMapper objectMapper;

    public AudioRelayRequestValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ValidatedAudioRelayRequest validateJson(AudioRelayMode relayMode, StoredRequestBody storedRequestBody) {
        JsonNode rootNode = readJson(storedRequestBody);
        String model = readText(rootNode, "model");
        String responseFormat = readText(rootNode, "response_format");
        String input = readText(rootNode, "input");
        ValidatedAudioRelayRequest request = buildValidatedRequest(relayMode, model, responseFormat, input, null);
        return new ValidatedAudioRelayRequest(
                request.getRelayMode(),
                request.getModel(),
                request.getResponseFormat(),
                request.getInput(),
                normalizeJsonBody(rootNode, request.getModel())
        );
    }

    public ValidatedAudioRelayRequest validateMultipart(AudioRelayMode relayMode, HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || !MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.MULTIPART_FORM_DATA)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Audio request must use multipart/form-data");
        }
        return buildValidatedRequest(relayMode, request.getParameter("model"), request.getParameter("response_format"), null, null);
    }

    private ValidatedAudioRelayRequest buildValidatedRequest(AudioRelayMode relayMode,
                                                             String model,
                                                             String responseFormat,
                                                             String input,
                                                             String jsonBody) {
        String resolvedModel = normalize(model);
        if (resolvedModel == null) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.DISTRIBUTOR_MODEL_NAME_REQUIRED);
        }
        String resolvedResponseFormat = normalize(responseFormat);
        if (relayMode != AudioRelayMode.SPEECH && resolvedResponseFormat == null) {
            resolvedResponseFormat = DEFAULT_RESPONSE_FORMAT;
        }
        return new ValidatedAudioRelayRequest(relayMode, resolvedModel, resolvedResponseFormat, normalize(input), jsonBody);
    }

    private String normalizeJsonBody(JsonNode rootNode, String model) {
        try {
            ObjectNode objectNode = rootNode != null && rootNode.isObject()
                    ? ((ObjectNode) rootNode).deepCopy()
                    : objectMapper.createObjectNode();
            objectNode.put("model", model);
            return objectMapper.writeValueAsString(objectNode);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid audio request body");
        }
    }

    private JsonNode readJson(StoredRequestBody storedRequestBody) {
        try {
            if (storedRequestBody == null || storedRequestBody.isEmpty()) {
                return objectMapper.createObjectNode();
            }
            return storedRequestBody.readJson(objectMapper);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid audio request body");
        }
    }

    private String readText(JsonNode node, String fieldName) {
        JsonNode fieldNode = node == null ? null : node.get(fieldName);
        if (fieldNode == null || !fieldNode.isTextual()) {
            return null;
        }
        return fieldNode.asText();
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
