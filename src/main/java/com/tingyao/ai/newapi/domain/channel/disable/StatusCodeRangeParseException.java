package com.tingyao.ai.newapi.domain.channel.disable;

import java.util.List;

/** HTTP 状态码规则包含非法片段时抛出。 */
public class StatusCodeRangeParseException extends IllegalArgumentException {

    private final List<String> invalidTokens;

    public StatusCodeRangeParseException(List<String> invalidTokens) {
        super("invalid http status code rules: " + String.join(", ", invalidTokens));
        this.invalidTokens = List.copyOf(invalidTokens);
    }

    public List<String> getInvalidTokens() {
        return invalidTokens;
    }
}
