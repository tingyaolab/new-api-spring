package com.tingyao.ai.newapi.domain.relay.image.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.util.LinkedHashMap;
import java.util.Map;

/** 已完成边界校验的生图请求。 */
public class ValidatedImageRelayRequest {

    private final ImageGenerationRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedImageRelayRequest(ImageGenerationRequest request, JsonNode rootNode, byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedImageRelayRequest(ImageGenerationRequest request,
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

    public ImageGenerationRequest getRequest() {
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

    public ValidatedImageRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedImageRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }
}
