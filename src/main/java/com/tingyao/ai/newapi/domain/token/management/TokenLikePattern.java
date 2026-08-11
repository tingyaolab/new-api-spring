package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;

/** 对齐 Go Token 搜索的 LIKE 输入限制。 */
public final class TokenLikePattern {

    private TokenLikePattern() {
    }

    public static String sanitize(String input) {
        String pattern = input.replace("!", "!!").replace("_", "!_");
        int wildcardCount = countWildcards(pattern);
        if (pattern.contains("%%") || wildcardCount > 2) {
            throw invalidPattern();
        }
        if (wildcardCount > 0 && pattern.replace("%", "").length() < 2) {
            throw invalidPattern();
        }
        return pattern;
    }

    private static int countWildcards(String pattern) {
        return (int) pattern.chars().filter(character -> character == '%').count();
    }

    private static BusinessException invalidPattern() {
        return new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid token search pattern");
    }
}
