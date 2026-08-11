package com.tingyao.ai.newapi.common.context;

public final class TokenContextHolder {

    private static final ThreadLocal<TokenContext> TOKEN_CONTEXT = new ThreadLocal<>();

    private TokenContextHolder() {
    }

    public static void set(TokenContext tokenContext) {
        TOKEN_CONTEXT.set(tokenContext);
    }

    public static TokenContext get() {
        return TOKEN_CONTEXT.get();
    }

    public static void clear() {
        TOKEN_CONTEXT.remove();
    }
}
