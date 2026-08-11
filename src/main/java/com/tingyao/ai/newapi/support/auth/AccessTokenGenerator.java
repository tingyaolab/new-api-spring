package com.tingyao.ai.newapi.support.auth;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class AccessTokenGenerator {

    private static final char[] TOKEN_CHARSET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            .toCharArray();

    private static final int DEFAULT_TOKEN_LENGTH = 32;

    private final SecureRandom secureRandom;

    public AccessTokenGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    public String generate() {
        char[] tokenChars = new char[DEFAULT_TOKEN_LENGTH];
        for (int index = 0; index < tokenChars.length; index++) {
            tokenChars[index] = TOKEN_CHARSET[secureRandom.nextInt(TOKEN_CHARSET.length)];
        }
        return new String(tokenChars);
    }
}
