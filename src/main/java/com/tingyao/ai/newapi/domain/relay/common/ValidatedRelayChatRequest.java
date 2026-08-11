package com.tingyao.ai.newapi.domain.relay.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;

import java.util.LinkedHashMap;
import java.util.Map;

public class ValidatedRelayChatRequest {

    private final RelayChatCompletionRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedRelayChatRequest(RelayChatCompletionRequest request,
                                     JsonNode rootNode,
                                     byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null);
    }

    public ValidatedRelayChatRequest(RelayChatCompletionRequest request,
                                     JsonNode rootNode,
                                     byte[] rawRequestBody,
                                     String requestPath) {
        this(request, rootNode, rawRequestBody, requestPath, Map.of());
    }

    public ValidatedRelayChatRequest(RelayChatCompletionRequest request,
                                     JsonNode rootNode,
                                     byte[] rawRequestBody,
                                     String requestPath,
                                     Map<String, String> requestHeaders) {
        this.request = request;
        this.rootNode = rootNode;
        this.rawRequestBody = rawRequestBody;
        this.requestPath = requestPath;
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public RelayChatCompletionRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public byte[] getRawRequestBody() {
        return rawRequestBody;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public Map<String, String> getRequestHeaders() {
        return requestHeaders;
    }

    public ValidatedRelayChatRequest withRequestPath(String requestPath) {
        return new ValidatedRelayChatRequest(request, rootNode, rawRequestBody, requestPath, requestHeaders);
    }

    public ValidatedRelayChatRequest withRequestContext(String requestPath, Map<String, String> requestHeaders) {
        return new ValidatedRelayChatRequest(request, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
