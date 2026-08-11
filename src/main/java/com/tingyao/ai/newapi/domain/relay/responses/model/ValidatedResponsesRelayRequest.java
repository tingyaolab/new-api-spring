package com.tingyao.ai.newapi.domain.relay.responses.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import com.tingyao.ai.newapi.web.dto.relay.responses.ResponsesRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已完成协议校验的 Responses 请求。 */
public class ValidatedResponsesRelayRequest {

    private final ResponsesRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedResponsesRelayRequest(ResponsesRequest request, JsonNode rootNode, byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedResponsesRelayRequest(ResponsesRequest request, JsonNode rootNode, byte[] rawRequestBody,
                                           String requestPath, Map<String, String> requestHeaders) {
        this.request = request;
        this.rootNode = rootNode;
        this.rawRequestBody = rawRequestBody;
        this.requestPath = requestPath;
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public ResponsesRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public ValidatedResponsesRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedResponsesRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /** 仅用于复用选路、计费和安全治理；实际转发仍使用原始 Responses 请求。 */
    public ValidatedRelayChatRequest toRelayContextRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel());
        contextRequest.setStream(request.getStream());
        JsonNode maxOutputTokens = request.getMaxOutputTokens();
        if (maxOutputTokens != null && maxOutputTokens.isIntegralNumber()
                && maxOutputTokens.canConvertToInt() && maxOutputTokens.intValue() >= 0) {
            contextRequest.setMaxCompletionTokens(maxOutputTokens.intValue());
        }
        RelayChatMessage inputMessage = new RelayChatMessage();
        inputMessage.setRole("user");
        inputMessage.setContent(request.getInput().deepCopy());
        contextRequest.setMessages(List.of(inputMessage));
        return new ValidatedRelayChatRequest(contextRequest, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
