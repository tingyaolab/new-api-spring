package com.tingyao.ai.newapi.domain.token.key;

public final class TokenConstants {

    public static final String TOKEN_PREFIX = "sk-";

    public static final int STATUS_ENABLED = 1;
    public static final int STATUS_DISABLED = 2;
    public static final int STATUS_EXPIRED = 3;
    public static final int STATUS_EXHAUSTED = 4;

    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_TOKEN_NAME_LENGTH = 50;
    public static final int MAX_TOKENS_PER_USER = 100;
    public static final int RANDOM_TOKEN_LENGTH = 48;
    public static final int MASK_VISIBLE_PREFIX_LENGTH = 4;
    public static final int MASK_VISIBLE_SUFFIX_LENGTH = 4;
    public static final String MASK_CONTENT = "**********";

    private TokenConstants() {
    }
}
