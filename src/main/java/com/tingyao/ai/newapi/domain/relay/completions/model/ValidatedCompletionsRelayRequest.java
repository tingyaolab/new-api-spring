package com.tingyao.ai.newapi.domain.relay.completions.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayCompletionsRequest;
import java.util.LinkedHashMap;
import java.util.Map;

/** 已校验且冻结原始请求的旧版 Completions 协议对象。 */
public class ValidatedCompletionsRelayRequest {

    /** 协议字段快照。 */
    private final RelayCompletionsRequest request;
    /** 原始 JSON 对象。 */
    private final JsonNode rootNode;
    /** 原始请求体。 */
    private final byte[] rawRequestBody;
    /** 客户端请求路径。 */
    private final String requestPath;
    /** 客户端请求头快照。 */
    private final Map<String, String> requestHeaders;

    public ValidatedCompletionsRelayRequest(RelayCompletionsRequest request,
                                            JsonNode rootNode,
                                            byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedCompletionsRelayRequest(RelayCompletionsRequest request,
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

    public RelayCompletionsRequest getRequest() {
        return request;
    }

    public ValidatedCompletionsRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedCompletionsRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /** 共享主链只消费治理字段，实际发送仍使用未经协议转换的原始 JSON。 */
    public ValidatedRelayChatRequest toTextRelayRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel());
        contextRequest.setPrompt(request.getPrompt());
        contextRequest.setStream(request.getStream());
        contextRequest.setStreamOptions(request.getStreamOptions());
        contextRequest.setMaxTokens(request.getMaxTokens());
        contextRequest.setMaxCompletionTokens(request.getMaxCompletionTokens());
        return new ValidatedRelayChatRequest(
                contextRequest, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
