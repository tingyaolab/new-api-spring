package com.tingyao.ai.newapi.domain.relay.image.model;

import java.util.Map;

/** 已完成认证和覆盖规则处理的 Imagen 出站请求。 */
public class PreparedVertexImagenRequest {

    private final String url;
    private final String body;
    private final Map<String, String> targetHeaders;
    private final Map<String, String> overrideHeaders;

    public PreparedVertexImagenRequest(String url,
                                       String body,
                                       Map<String, String> targetHeaders,
                                       Map<String, String> overrideHeaders) {
        this.url = url;
        this.body = body;
        this.targetHeaders = targetHeaders;
        this.overrideHeaders = overrideHeaders;
    }

    public String getUrl() {
        return url;
    }

    public String getBody() {
        return body;
    }

    public Map<String, String> getTargetHeaders() {
        return targetHeaders;
    }

    public Map<String, String> getOverrideHeaders() {
        return overrideHeaders;
    }
}
