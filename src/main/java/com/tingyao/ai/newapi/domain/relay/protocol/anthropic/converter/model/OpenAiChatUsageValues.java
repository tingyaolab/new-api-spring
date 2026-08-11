package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.model;

/** OpenAI Chat 用量转换过程中使用的标准化数值。 */
public class OpenAiChatUsageValues {

    // 保留 OpenAI 原始输入，供内部账务和总量计算使用。
    private final int promptTokens;
    // Claude 协议展示时扣除缓存重叠后的输入。
    private final int inputTokens;
    private final int outputTokens;
    // 缓存读取和总写入量用于两种协议间的用量映射。
    private final int cachedTokens;
    private final int cacheCreationTokens;
    private final int cacheCreation5mTokens;
    private final int cacheCreation1hTokens;
    // 未声明期限的缓存写入量按 Go 规则归并至 5 分钟期限。
    private final int normalized5mTokens;

    public OpenAiChatUsageValues(int promptTokens,
                                 int inputTokens,
                                 int outputTokens,
                                 int cachedTokens,
                                 int cacheCreationTokens,
                                 int cacheCreation5mTokens,
                                 int cacheCreation1hTokens,
                                 int normalized5mTokens) {
        this.promptTokens = promptTokens;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.cachedTokens = cachedTokens;
        this.cacheCreationTokens = cacheCreationTokens;
        this.cacheCreation5mTokens = cacheCreation5mTokens;
        this.cacheCreation1hTokens = cacheCreation1hTokens;
        this.normalized5mTokens = normalized5mTokens;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getInputTokens() {
        return inputTokens;
    }

    public int getOutputTokens() {
        return outputTokens;
    }

    public int getCachedTokens() {
        return cachedTokens;
    }

    public int getCacheCreationTokens() {
        return cacheCreationTokens;
    }

    public int getCacheCreation5mTokens() {
        return cacheCreation5mTokens;
    }

    public int getCacheCreation1hTokens() {
        return cacheCreation1hTokens;
    }

    public int getNormalized5mTokens() {
        return normalized5mTokens;
    }
}
