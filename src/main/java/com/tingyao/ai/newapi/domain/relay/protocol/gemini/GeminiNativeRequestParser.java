package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
@Service
public class GeminiNativeRequestParser {

    private static final String ACTION_GENERATE_CONTENT = "generateContent";
    private static final String ACTION_STREAM_GENERATE_CONTENT = "streamGenerateContent";

    private final ObjectMapper objectMapper;

    public GeminiNativeRequestParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public GeminiNativeRequest parse(String modelAction,
                                     StoredRequestBody storedRequestBody,
                                     HttpServletRequest servletRequest) {
        ParsedModelAction parsedModelAction = parseModelAction(modelAction);
        JsonNode rootNode = readRootNode(storedRequestBody);
        validateGenerateContentRequest(rootNode);

        boolean stream = isStreamRequest(parsedModelAction.getAction(), servletRequest);
        RelayChatCompletionRequest relayRequest = buildRelayRequest(parsedModelAction.getModel(), rootNode, stream);
        ValidatedRelayChatRequest validatedRelayRequest = new ValidatedRelayChatRequest(
                relayRequest,
                rootNode,
                new byte[0],
                servletRequest == null ? null : servletRequest.getRequestURI(),
                captureRequestHeaders(servletRequest)
        );
        return new GeminiNativeRequest(
                parsedModelAction.getModel(),
                parsedModelAction.getAction(),
                stream,
                validatedRelayRequest
        );
    }

    private ParsedModelAction parseModelAction(String modelAction) {
        if (modelAction == null || modelAction.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini model action is required");
        }
        int actionSeparatorIndex = modelAction.lastIndexOf(':');
        if (actionSeparatorIndex <= 0 || actionSeparatorIndex == modelAction.length() - 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini model action is invalid");
        }
        String model = modelAction.substring(0, actionSeparatorIndex).trim();
        String action = modelAction.substring(actionSeparatorIndex + 1).trim();
        if (model.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini model is required");
        }
        if (!ACTION_GENERATE_CONTENT.equals(action) && !ACTION_STREAM_GENERATE_CONTENT.equals(action)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported Gemini action");
        }
        return new ParsedModelAction(model, action);
    }

    private JsonNode readRootNode(StoredRequestBody storedRequestBody) {
        if (storedRequestBody == null || storedRequestBody.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini request body is required");
        }
        try {
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (rootNode == null || !rootNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini request body must be a JSON object");
            }
            return rootNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini request body is invalid");
        }
    }

    private void validateGenerateContentRequest(JsonNode rootNode) {
        JsonNode contentsNode = rootNode.get("contents");
        if (contentsNode == null || !contentsNode.isArray() || contentsNode.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini contents is required");
        }
    }

    private boolean isStreamRequest(String action, HttpServletRequest servletRequest) {
        String alt = servletRequest == null ? null : servletRequest.getParameter("alt");
        return ACTION_STREAM_GENERATE_CONTENT.equals(action) || "sse".equalsIgnoreCase(alt);
    }

    private RelayChatCompletionRequest buildRelayRequest(String model, JsonNode rootNode, boolean stream) {
        RelayChatMessage syntheticMessage = new RelayChatMessage();
        syntheticMessage.setRole("user");
        syntheticMessage.setContent(rootNode.get("contents"));

        RelayChatCompletionRequest relayRequest = new RelayChatCompletionRequest();
        relayRequest.setModel(model);
        relayRequest.setMessages(List.of(syntheticMessage));
        relayRequest.setStream(stream);
        relayRequest.setMaxTokens(resolveMaxOutputTokens(rootNode));
        return relayRequest;
    }

    private Integer resolveMaxOutputTokens(JsonNode rootNode) {
        JsonNode generationConfigNode = rootNode.get("generationConfig");
        if (generationConfigNode == null || !generationConfigNode.isObject()) {
            generationConfigNode = rootNode.get("generation_config");
        }
        if (generationConfigNode == null || !generationConfigNode.isObject()) {
            return null;
        }
        JsonNode maxOutputTokensNode = generationConfigNode.get("maxOutputTokens");
        if (maxOutputTokensNode == null || !maxOutputTokensNode.canConvertToInt()) {
            maxOutputTokensNode = generationConfigNode.get("max_output_tokens");
        }
        if (maxOutputTokensNode == null || !maxOutputTokensNode.canConvertToInt()) {
            return null;
        }
        return maxOutputTokensNode.intValue();
    }

    private Map<String, String> captureRequestHeaders(HttpServletRequest servletRequest) {
        if (servletRequest == null) {
            return Map.of();
        }
        Map<String, String> headers = new LinkedHashMap<>();
        servletRequest.getHeaderNames().asIterator().forEachRemaining(name -> headers.put(name, servletRequest.getHeader(name)));
        return headers;
    }

    private static class ParsedModelAction {

        private final String model;
        private final String action;

        private ParsedModelAction(String model, String action) {
            this.model = model;
            this.action = action;
        }

        public String getModel() {
            return model;
        }

        public String getAction() {
            return action;
        }
    }
}
