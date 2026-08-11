package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import java.util.Locale;

/** OpenAI Chat finish_reason 到 Claude stop_reason 的无状态映射。 */
public final class OpenAiChatStopReasonConverter {

    private OpenAiChatStopReasonConverter() {
    }

    public static String convert(String finishReason) {
        if (finishReason == null || finishReason.isBlank()) {
            return "";
        }
        return switch (finishReason.toLowerCase(Locale.ROOT)) {
            case "stop" -> "end_turn";
            case "stop_sequence" -> "stop_sequence";
            case "length", "max_tokens" -> "max_tokens";
            case "content_filter" -> "refusal";
            case "tool_calls" -> "tool_use";
            default -> finishReason;
        };
    }
}
