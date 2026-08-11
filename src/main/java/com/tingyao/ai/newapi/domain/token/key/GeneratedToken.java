package com.tingyao.ai.newapi.domain.token.key;

public class GeneratedToken {

    private final String rawKey;
    private final String keyPrefix;

    public GeneratedToken(String rawKey, String keyPrefix) {
        this.rawKey = rawKey;
        this.keyPrefix = keyPrefix;
    }

    public String getRawKey() {
        return rawKey;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

}
