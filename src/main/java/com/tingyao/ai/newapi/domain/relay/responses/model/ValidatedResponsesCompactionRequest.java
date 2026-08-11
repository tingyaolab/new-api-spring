package com.tingyao.ai.newapi.domain.relay.responses.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import com.tingyao.ai.newapi.web.dto.relay.responses.ResponsesCompactionRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已完成协议校验的 Responses Compact 请求。 */
public class ValidatedResponsesCompactionRequest {

    private final ResponsesCompactionRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedResponsesCompactionRequest(ResponsesCompactionRequest request, JsonNode rootNode,
                                               byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedResponsesCompactionRequest(ResponsesCompactionRequest request, JsonNode rootNode,
                                                byte[] rawRequestBody, String requestPath,
                                                Map<String, String> requestHeaders) {
        this.request = request;
        this.rootNode = rootNode;
        this.rawRequestBody = rawRequestBody;
        this.requestPath = requestPath;
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public ResponsesCompactionRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public ValidatedResponsesCompactionRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedResponsesCompactionRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /** Compact 仍复用统一选路、预扣费与日志链路。 */
    public ValidatedRelayChatRequest toRelayContextRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel());
        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        message.setContent(request.getInput() == null ? TextNode.valueOf("") : request.getInput().deepCopy());
        contextRequest.setMessages(List.of(message));
        return new ValidatedRelayChatRequest(contextRequest, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
