package com.tingyao.ai.newapi.domain.auth.oauth;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** 生成 Go GetRandomString(12) 兼容的字母数字 state。 */
@Component
public class OAuthStateGenerator {

    private static final char[] ALPHANUMERIC =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final int STATE_LENGTH = 12;

    private final SecureRandom secureRandom;

    public OAuthStateGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    public String generate() {
        char[] state = new char[STATE_LENGTH];
        for (int index = 0; index < state.length; index++) {
            state[index] = ALPHANUMERIC[secureRandom.nextInt(ALPHANUMERIC.length)];
        }
        return new String(state);
    }
}
