package com.tingyao.ai.newapi.domain.relay.embedding.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import com.tingyao.ai.newapi.web.dto.relay.embedding.EmbeddingRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已完成协议校验的 Embeddings 请求。 */
public class ValidatedEmbeddingRelayRequest {

    private final EmbeddingRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedEmbeddingRelayRequest(EmbeddingRequest request, JsonNode rootNode, byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedEmbeddingRelayRequest(EmbeddingRequest request,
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

    public EmbeddingRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public ValidatedEmbeddingRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedEmbeddingRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /**
     * 仅为复用现有选路、计费和治理编排构造内部上下文；上游仍使用原始 Embeddings 请求体。
     */
    public ValidatedRelayChatRequest toRelayContextRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel() == null ? "" : request.getModel());

        RelayChatMessage inputMessage = new RelayChatMessage();
        inputMessage.setRole("user");
        inputMessage.setContent(request.getInput().deepCopy());
        contextRequest.setMessages(List.of(inputMessage));

        return new ValidatedRelayChatRequest(
                contextRequest,
                rootNode,
                rawRequestBody,
                requestPath,
                requestHeaders
        );
    }
}
