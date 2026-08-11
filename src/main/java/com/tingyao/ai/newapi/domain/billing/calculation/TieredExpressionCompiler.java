package com.tingyao.ai.newapi.domain.billing.calculation;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 阶梯表达式 tokenizer 与 SHA-256 编译缓存。 */
class TieredExpressionCompiler {

    private static final int MAX_CACHE_SIZE = 256;

    private final Map<String, TieredCompiledExpression> cache = new ConcurrentHashMap<>();

    TieredCompiledExpression compile(String expression) {
        String cacheKey = hash(expression);
        TieredCompiledExpression existing = cache.get(cacheKey);
        if (existing != null) {
            return existing;
        }
        synchronized (cache) {
            existing = cache.get(cacheKey);
            if (existing != null) {
                return existing;
            }
            if (cache.size() >= MAX_CACHE_SIZE) {
                cache.clear();
            }
            TieredCompiledExpression compiled = tokenize(stripVersion(expression));
            cache.put(cacheKey, compiled);
            return compiled;
        }
    }

    int cacheSize() {
        return cache.size();
    }

    void invalidateCache() {
        cache.clear();
    }

    private TieredCompiledExpression tokenize(String expression) {
        List<TieredExpressionToken> tokens = new ArrayList<>();
        Set<String> identifiers = new LinkedHashSet<>();
        int position = 0;
        while (position < expression.length()) {
            char character = expression.charAt(position);
            if (Character.isWhitespace(character)) {
                position++;
                continue;
            }
            if (character == '"') {
                position = readString(expression, position, tokens);
                continue;
            }
            if (Character.isDigit(character) || character == '.') {
                position = readNumber(expression, position, tokens);
                continue;
            }
            if (Character.isLetter(character) || character == '_') {
                position = readIdentifier(expression, position, tokens, identifiers);
                continue;
            }
            String twoCharacters = position + 1 < expression.length()
                    ? expression.substring(position, position + 2) : "";
            if (Set.of("&&", "||", "==", "!=", "<=", ">=").contains(twoCharacters)) {
                tokens.add(new TieredExpressionToken(TieredExpressionToken.Type.SYMBOL, twoCharacters));
                position += 2;
                continue;
            }
            if ("+-*/!<>()?,:".indexOf(character) >= 0) {
                tokens.add(new TieredExpressionToken(
                        TieredExpressionToken.Type.SYMBOL, String.valueOf(character)));
                position++;
                continue;
            }
            throw invalid();
        }
        tokens.add(new TieredExpressionToken(TieredExpressionToken.Type.END, ""));
        return new TieredCompiledExpression(List.copyOf(tokens), Set.copyOf(identifiers));
    }

    private int readString(String expression, int start, List<TieredExpressionToken> tokens) {
        StringBuilder value = new StringBuilder();
        int position = start + 1;
        boolean closed = false;
        while (position < expression.length()) {
            char character = expression.charAt(position++);
            if (character == '"') {
                closed = true;
                break;
            }
            if (character == '\\' && position < expression.length()) {
                value.append(expression.charAt(position++));
            } else {
                value.append(character);
            }
        }
        if (!closed) {
            throw invalid();
        }
        tokens.add(new TieredExpressionToken(TieredExpressionToken.Type.STRING, value.toString()));
        return position;
    }

    private int readNumber(String expression, int start, List<TieredExpressionToken> tokens) {
        int position = start + 1;
        while (position < expression.length()) {
            char character = expression.charAt(position);
            if (!Character.isDigit(character) && character != '.') {
                break;
            }
            position++;
        }
        tokens.add(new TieredExpressionToken(
                TieredExpressionToken.Type.NUMBER, expression.substring(start, position)));
        return position;
    }

    private int readIdentifier(String expression,
                               int start,
                               List<TieredExpressionToken> tokens,
                               Set<String> identifiers) {
        int position = start + 1;
        while (position < expression.length()) {
            char character = expression.charAt(position);
            if (!Character.isLetterOrDigit(character) && character != '_') {
                break;
            }
            position++;
        }
        String identifier = expression.substring(start, position);
        identifiers.add(identifier);
        tokens.add(new TieredExpressionToken(TieredExpressionToken.Type.IDENTIFIER, identifier));
        return position;
    }

    private String hash(String expression) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(expression.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String stripVersion(String expression) {
        return expression.startsWith("v1:") ? expression.substring(3) : expression;
    }

    private I18nBusinessException invalid() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
    }
}
