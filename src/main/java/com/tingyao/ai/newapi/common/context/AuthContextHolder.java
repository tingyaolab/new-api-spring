package com.tingyao.ai.newapi.common.context;

public final class AuthContextHolder {

    private static final ThreadLocal<AuthContext> AUTH_CONTEXT = new ThreadLocal<>();

    private AuthContextHolder() {
    }

    public static void set(AuthContext authContext) {
        AUTH_CONTEXT.set(authContext);
    }

    public static AuthContext get() {
        return AUTH_CONTEXT.get();
    }

    public static void clear() {
        AUTH_CONTEXT.remove();
    }
}
