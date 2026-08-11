package com.tingyao.ai.newapi.common.context;

public class RequestContext {

    private final String requestId;
    private final String method;
    private final String path;

    public RequestContext(String requestId, String method, String path) {
        this.requestId = requestId;
        this.method = method;
        this.path = path;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }
}
