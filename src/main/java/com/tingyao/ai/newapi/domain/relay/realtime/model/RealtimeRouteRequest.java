package com.tingyao.ai.newapi.domain.relay.realtime.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/** 实时会话建立前用于选路的协议无关请求信息。 */
public class RealtimeRouteRequest {

    private final String model;
    private final String requestPath;
    private final JsonNode requestBody;
    private final Map<String, String> requestHeaders;
    private final int retryIndex;
    private final Integer requestedChannelId;

    public RealtimeRouteRequest(String model, String requestPath, JsonNode requestBody,
                                Map<String, String> requestHeaders, int retryIndex,
                                Integer requestedChannelId) {
        this.model = model;
        this.requestPath = requestPath;
        this.requestBody = requestBody;
        this.requestHeaders = requestHeaders;
        this.retryIndex = Math.max(retryIndex, 0);
        this.requestedChannelId = requestedChannelId;
    }

    public String getModel() {
        return model;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public JsonNode getRequestBody() {
        return requestBody;
    }

    public Map<String, String> getRequestHeaders() {
        return requestHeaders;
    }

    public int getRetryIndex() {
        return retryIndex;
    }

    public Integer getRequestedChannelId() {
        return requestedChannelId;
    }
}
