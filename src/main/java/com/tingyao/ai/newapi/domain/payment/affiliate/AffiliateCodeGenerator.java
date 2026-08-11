package com.tingyao.ai.newapi.domain.payment.affiliate;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** 生成与 Go GetRandomString 一致的四位字母数字邀请码。 */
@Component
public class AffiliateCodeGenerator {

    private static final char[] CODE_CHARSET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            .toCharArray();
    private static final int CODE_LENGTH = 4;

    private final SecureRandom secureRandom;

    public AffiliateCodeGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    public String generate() {
        char[] codeChars = new char[CODE_LENGTH];
        for (int index = 0; index < codeChars.length; index++) {
            codeChars[index] = CODE_CHARSET[secureRandom.nextInt(CODE_CHARSET.length)];
        }
        return new String(codeChars);
    }
}
