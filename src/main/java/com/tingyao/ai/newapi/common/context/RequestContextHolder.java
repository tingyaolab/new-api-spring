package com.tingyao.ai.newapi.common.context;

import java.util.Optional;

public final class RequestContextHolder {

    private static final ThreadLocal<RequestContext> CONTEXT = new ThreadLocal<>();

    private RequestContextHolder() {
    }

    public static void set(RequestContext requestContext) {
        CONTEXT.set(requestContext);
    }

    public static Optional<RequestContext> get() {
        return Optional.ofNullable(CONTEXT.get());
    }

    public static String getRequestId() {
        return get().map(RequestContext::getRequestId).orElse("N/A");
    }

    public static void clear() {
        CONTEXT.remove();
    }
}
