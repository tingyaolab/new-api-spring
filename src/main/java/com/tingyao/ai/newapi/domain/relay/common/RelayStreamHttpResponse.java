package com.tingyao.ai.newapi.domain.relay.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

public class RelayStreamHttpResponse {

    private final HttpStatusCode statusCode;
    private final HttpHeaders headers;
    private final StreamingResponseBody streamingResponseBody;

    public RelayStreamHttpResponse(HttpStatusCode statusCode,
                                   HttpHeaders headers,
                                   StreamingResponseBody streamingResponseBody) {
        this.statusCode = statusCode;
        this.headers = headers;
        this.streamingResponseBody = streamingResponseBody;
    }

    public HttpStatusCode getStatusCode() {
        return statusCode;
    }

    public HttpHeaders getHeaders() {
        return headers;
    }

    public StreamingResponseBody getStreamingResponseBody() {
        return streamingResponseBody;
    }
}
