package com.tingyao.ai.newapi.domain.relay.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;

public class RelayHttpResponse {

    private final HttpStatusCode statusCode;
    private final HttpHeaders headers;
    private final String body;
    private final byte[] bodyBytes;
    private final String usageBody;
    private final String upstreamRequestId;

    public RelayHttpResponse(HttpStatusCode statusCode,
                             HttpHeaders headers,
                             String body,
                             String upstreamRequestId) {
        this(statusCode, headers, body, null, body, upstreamRequestId);
    }

    public RelayHttpResponse(HttpStatusCode statusCode,
                             HttpHeaders headers,
                             String body,
                             byte[] bodyBytes,
                             String upstreamRequestId) {
        this(statusCode, headers, body, bodyBytes, body, upstreamRequestId);
    }

    /** 展示体可经协议转换，计费用量始终保留上游原始响应。 */
    public RelayHttpResponse(HttpStatusCode statusCode,
                             HttpHeaders headers,
                             String body,
                             byte[] bodyBytes,
                             String usageBody,
                             String upstreamRequestId) {
        this.statusCode = statusCode;
        this.headers = headers;
        this.body = body;
        this.bodyBytes = bodyBytes;
        this.usageBody = usageBody;
        this.upstreamRequestId = upstreamRequestId;
    }

    public HttpStatusCode getStatusCode() {
        return statusCode;
    }

    public HttpHeaders getHeaders() {
        return headers;
    }

    public String getBody() {
        return body;
    }

    public byte[] getBodyBytes() {
        return bodyBytes;
    }

    public String getUsageBody() {
        return usageBody;
    }

    public String getUpstreamRequestId() {
        return upstreamRequestId;
    }
}
