package com.tingyao.ai.newapi.domain.relay.common;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;

import java.io.InputStream;

public class RelayStreamUpstreamResponse implements AutoCloseable {

    private final HttpStatusCode statusCode;
    private final HttpHeaders headers;
    private final InputStream bodyStream;
    private final String bufferedBody;
    private final String bufferedReason;
    private final String upstreamRequestId;

    private RelayStreamUpstreamResponse(HttpStatusCode statusCode,
                                        HttpHeaders headers,
                                        InputStream bodyStream,
                                        String bufferedBody,
                                        String bufferedReason,
                                        String upstreamRequestId) {
        this.statusCode = statusCode;
        this.headers = headers;
        this.bodyStream = bodyStream;
        this.bufferedBody = bufferedBody;
        this.bufferedReason = bufferedReason;
        this.upstreamRequestId = upstreamRequestId;
    }

    public static RelayStreamUpstreamResponse stream(HttpStatusCode statusCode,
                                                     HttpHeaders headers,
                                                     InputStream bodyStream,
                                                     String upstreamRequestId) {
        return new RelayStreamUpstreamResponse(statusCode, headers, bodyStream, null, null, upstreamRequestId);
    }

    public static RelayStreamUpstreamResponse buffered(HttpStatusCode statusCode,
                                                       HttpHeaders headers,
                                                       String bufferedBody,
                                                       String bufferedReason,
                                                       String upstreamRequestId) {
        return new RelayStreamUpstreamResponse(statusCode, headers, null, bufferedBody, bufferedReason, upstreamRequestId);
    }

    public HttpStatusCode getStatusCode() {
        return statusCode;
    }

    public HttpHeaders getHeaders() {
        return headers;
    }

    public InputStream getBodyStream() {
        return bodyStream;
    }

    public boolean hasBufferedBody() {
        return bufferedBody != null;
    }

    public String getBufferedBody() {
        return bufferedBody;
    }

    public String getBufferedReason() {
        return bufferedReason;
    }

    public String getUpstreamRequestId() {
        return upstreamRequestId;
    }

    @Override
    public void close() {
        if (bodyStream != null) {
            try {
                bodyStream.close();
            } catch (Exception ignored) {
                // Stream close failures should not mask relay post actions.
            }
        }
    }
}
