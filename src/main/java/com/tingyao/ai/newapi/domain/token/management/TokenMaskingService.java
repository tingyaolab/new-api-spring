package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.domain.token.key.TokenConstants;
import org.springframework.stereotype.Component;
@Component
public class TokenMaskingService {

    public String mask(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return rawKey;
        }
        if (rawKey.length() <= TokenConstants.MASK_VISIBLE_PREFIX_LENGTH + TokenConstants.MASK_VISIBLE_SUFFIX_LENGTH) {
            return rawKey;
        }

        String prefix = rawKey.substring(0, TokenConstants.MASK_VISIBLE_PREFIX_LENGTH);
        String suffix = rawKey.substring(rawKey.length() - TokenConstants.MASK_VISIBLE_SUFFIX_LENGTH);
        return prefix + TokenConstants.MASK_CONTENT + suffix;
    }
}
