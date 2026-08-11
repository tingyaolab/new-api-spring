package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.model.OpenAiChatUsageValues;
import org.springframework.stereotype.Component;

/** 统一转换 OpenAI Chat 用量的客户端展示语义和内部结算语义。 */
@Component
public class OpenAiChatToAnthropicUsageConverter {

    private final ObjectMapper objectMapper;

    public OpenAiChatToAnthropicUsageConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ObjectNode convertToClaudeUsage(JsonNode openAiUsage) {
        OpenAiChatUsageValues usageValues = readUsageValues(openAiUsage);
        // 该对象仅服务 Claude 客户端协议展示，不能替代内部 OpenAI 结算快照。
        ObjectNode claudeUsage = objectMapper.createObjectNode();
        claudeUsage.put("input_tokens", usageValues.getInputTokens());
        claudeUsage.put("cache_creation_input_tokens", usageValues.getCacheCreationTokens());
        claudeUsage.put("cache_read_input_tokens", usageValues.getCachedTokens());
        claudeUsage.put("output_tokens", usageValues.getOutputTokens());
        claudeUsage.put("claude_cache_creation_5_m_tokens", usageValues.getNormalized5mTokens());
        claudeUsage.put("claude_cache_creation_1_h_tokens", usageValues.getCacheCreation1hTokens());
        if (usageValues.getNormalized5mTokens() > 0 || usageValues.getCacheCreation1hTokens() > 0) {
            ObjectNode cacheCreation = claudeUsage.putObject("cache_creation");
            cacheCreation.put("ephemeral_5m_input_tokens", usageValues.getNormalized5mTokens());
            cacheCreation.put("ephemeral_1h_input_tokens", usageValues.getCacheCreation1hTokens());
        }
        return claudeUsage;
    }

    /** 结算继续使用 OpenAI 原始 prompt/completion 语义。 */
    public RelayUsageSnapshot extractOpenAiUsage(JsonNode openAiUsage) {
        OpenAiChatUsageValues usageValues = readUsageValues(openAiUsage);
        int totalTokens = readInt(openAiUsage, "total_tokens");
        if (totalTokens <= 0) {
            totalTokens = usageValues.getPromptTokens() + usageValues.getOutputTokens();
        }
        return new RelayUsageSnapshot(
                usageValues.getPromptTokens(),
                usageValues.getOutputTokens(),
                totalTokens,
                usageValues.getCachedTokens(),
                usageValues.getCacheCreationTokens(),
                usageValues.getCacheCreation5mTokens(),
                usageValues.getCacheCreation1hTokens(),
                readInt(openAiUsage.path("prompt_tokens_details"), "image_tokens"),
                readInt(openAiUsage.path("prompt_tokens_details"), "audio_tokens"),
                readInt(openAiUsage.path("completion_tokens_details"), "audio_tokens"),
                null,
                null
        );
    }

    private OpenAiChatUsageValues readUsageValues(JsonNode openAiUsage) {
        JsonNode promptDetails = openAiUsage.path("prompt_tokens_details");
        int promptTokens = readInt(openAiUsage, "prompt_tokens");
        int outputTokens = readInt(openAiUsage, "completion_tokens");
        int cachedTokens = readInt(promptDetails, "cached_tokens");
        int cacheCreationTokens = Math.max(
                readInt(promptDetails, "cached_creation_tokens"),
                readInt(promptDetails, "cache_write_tokens")
        );
        int cacheCreation5mTokens = readInt(openAiUsage, "cache_creation_input_tokens_5m");
        int cacheCreation1hTokens = readInt(openAiUsage, "cache_creation_input_tokens_1h");
        // 两种协议对 cache-write 的输入计数不同，需在展示层消除重叠。
        int inputTokens = promptTokens;
        if (readInt(promptDetails, "cache_write_tokens") > 0) {
            // OpenAI cache-write 已包含在 prompt_tokens，Claude 展示时必须剔除重叠前缀。
            inputTokens = Math.max(promptTokens - cachedTokens - cacheCreationTokens, 0);
        }
        int normalized5mTokens = cacheCreation5mTokens
                + Math.max(cacheCreationTokens - cacheCreation5mTokens - cacheCreation1hTokens, 0);
        // 未声明缓存期限的剩余写入量按 Go 实现归入 5 分钟缓存。
        return new OpenAiChatUsageValues(
                promptTokens,
                inputTokens,
                outputTokens,
                cachedTokens,
                cacheCreationTokens,
                cacheCreation5mTokens,
                cacheCreation1hTokens,
                normalized5mTokens
        );
    }

    private int readInt(JsonNode source, String fieldName) {
        JsonNode value = source.get(fieldName);
        return value != null && value.canConvertToInt() ? value.intValue() : 0;
    }

}
