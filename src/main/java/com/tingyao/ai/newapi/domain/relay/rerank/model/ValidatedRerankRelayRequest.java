package com.tingyao.ai.newapi.domain.relay.rerank.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import com.tingyao.ai.newapi.web.dto.relay.rerank.RerankRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已完成协议校验的 Rerank 请求。 */
public class ValidatedRerankRelayRequest {

    private final RerankRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedRerankRelayRequest(RerankRequest request, JsonNode rootNode, byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedRerankRelayRequest(RerankRequest request, JsonNode rootNode, byte[] rawRequestBody,
                                        String requestPath, Map<String, String> requestHeaders) {
        this.request = request;
        this.rootNode = rootNode;
        this.rawRequestBody = rawRequestBody;
        this.requestPath = requestPath;
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public RerankRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public ValidatedRerankRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedRerankRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /** 复用统一选路、预扣费与失败治理，上游仍提交原始 Rerank 协议。 */
    public ValidatedRelayChatRequest toRelayContextRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel() == null ? "" : request.getModel());
        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        message.setContent(rootNode.deepCopy());
        contextRequest.setMessages(List.of(message));
        return new ValidatedRelayChatRequest(contextRequest, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
