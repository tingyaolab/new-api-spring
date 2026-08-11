package com.tingyao.ai.newapi.domain.token.key;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;
@Component
public class TokenKeyGenerator {

    private static final char[] TOKEN_CHARSET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            .toCharArray();

    private final SecureRandom secureRandom;

    public TokenKeyGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    public GeneratedToken generate() {
        char[] randomChars = new char[TokenConstants.RANDOM_TOKEN_LENGTH];
        for (int index = 0; index < randomChars.length; index++) {
            randomChars[index] = TOKEN_CHARSET[secureRandom.nextInt(TOKEN_CHARSET.length)];
        }

        // Go tokens.key 仅保存随机原始值，sk- 由前端和客户端请求负责添加。
        String rawKey = new String(randomChars);
        String keyPrefix = rawKey.substring(0, Math.min(12, rawKey.length()));
        return new GeneratedToken(rawKey, keyPrefix);
    }
}
