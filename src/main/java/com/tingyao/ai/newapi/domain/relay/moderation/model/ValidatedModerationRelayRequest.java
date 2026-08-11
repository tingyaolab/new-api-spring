package com.tingyao.ai.newapi.domain.relay.moderation.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import com.tingyao.ai.newapi.web.dto.relay.moderation.ModerationRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已完成协议校验的 Moderations 请求。 */
public class ValidatedModerationRelayRequest {

    private final ModerationRequest request;
    private final JsonNode rootNode;
    private final byte[] rawRequestBody;
    private final String requestPath;
    private final Map<String, String> requestHeaders;

    public ValidatedModerationRelayRequest(ModerationRequest request, JsonNode rootNode, byte[] rawRequestBody) {
        this(request, rootNode, rawRequestBody, null, Map.of());
    }

    private ValidatedModerationRelayRequest(ModerationRequest request, JsonNode rootNode, byte[] rawRequestBody,
                                            String requestPath, Map<String, String> requestHeaders) {
        this.request = request;
        this.rootNode = rootNode;
        this.rawRequestBody = rawRequestBody;
        this.requestPath = requestPath;
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public ModerationRequest getRequest() {
        return request;
    }

    public JsonNode getRootNode() {
        return rootNode;
    }

    public ValidatedModerationRelayRequest withRequestContext(String path, Map<String, String> headers) {
        return new ValidatedModerationRelayRequest(request, rootNode, rawRequestBody, path, headers);
    }

    /** 使用原始输入构建内部治理上下文，上游仍发送 Moderations 请求。 */
    public ValidatedRelayChatRequest toRelayContextRequest() {
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel(request.getModel());
        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        message.setContent(request.getInput().deepCopy());
        contextRequest.setMessages(List.of(message));
        return new ValidatedRelayChatRequest(contextRequest, rootNode, rawRequestBody, requestPath, requestHeaders);
    }
}
