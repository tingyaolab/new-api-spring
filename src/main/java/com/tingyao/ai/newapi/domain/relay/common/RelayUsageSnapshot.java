package com.tingyao.ai.newapi.domain.relay.common;

import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;

public class RelayUsageSnapshot {

    private final int promptTokens;
    private final int completionTokens;
    private final int totalTokens;
    private final int cachedTokens;
    private final int cacheCreationTokens;
    private final int cacheCreation5mTokens;
    private final int cacheCreation1hTokens;
    private final int imageTokens;
    private final int outputImageTokens;
    private final int audioTokens;
    private final int completionAudioTokens;
    private final String usageSemantic;
    private final java.math.BigDecimal cost;

    public RelayUsageSnapshot(int promptTokens, int completionTokens, int totalTokens) {
        this(promptTokens, completionTokens, totalTokens, 0, 0, 0, 0, 0, 0, 0, null, null);
    }

    public RelayUsageSnapshot(int promptTokens,
                              int completionTokens,
                              int totalTokens,
                              int cachedTokens,
                              int cacheCreationTokens,
                              int imageTokens,
                              int audioTokens,
                              String usageSemantic) {
        this(promptTokens, completionTokens, totalTokens, cachedTokens, cacheCreationTokens, 0, 0, imageTokens, audioTokens, 0, usageSemantic, null);
    }

    public RelayUsageSnapshot(int promptTokens,
                              int completionTokens,
                              int totalTokens,
                              int cachedTokens,
                              int cacheCreationTokens,
                              int cacheCreation5mTokens,
                              int cacheCreation1hTokens,
                              int imageTokens,
                              int audioTokens,
                              String usageSemantic) {
        this(promptTokens, completionTokens, totalTokens, cachedTokens, cacheCreationTokens, cacheCreation5mTokens, cacheCreation1hTokens, imageTokens, audioTokens, 0, usageSemantic, null);
    }

    public RelayUsageSnapshot(int promptTokens,
                              int completionTokens,
                              int totalTokens,
                              int cachedTokens,
                              int cacheCreationTokens,
                              int cacheCreation5mTokens,
                              int cacheCreation1hTokens,
                              int imageTokens,
                              int audioTokens,
                              int completionAudioTokens,
                              String usageSemantic,
                              java.math.BigDecimal cost) {
        this(promptTokens, completionTokens, totalTokens, cachedTokens, cacheCreationTokens,
                cacheCreation5mTokens, cacheCreation1hTokens, imageTokens, 0, audioTokens,
                completionAudioTokens, usageSemantic, cost);
    }

    public RelayUsageSnapshot(int promptTokens,
                              int completionTokens,
                              int totalTokens,
                              int cachedTokens,
                              int cacheCreationTokens,
                              int cacheCreation5mTokens,
                              int cacheCreation1hTokens,
                              int imageTokens,
                              int outputImageTokens,
                              int audioTokens,
                              int completionAudioTokens,
                              String usageSemantic,
                              java.math.BigDecimal cost) {
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = totalTokens;
        this.cachedTokens = cachedTokens;
        this.cacheCreationTokens = cacheCreationTokens;
        this.cacheCreation5mTokens = cacheCreation5mTokens;
        this.cacheCreation1hTokens = cacheCreation1hTokens;
        this.imageTokens = imageTokens;
        this.outputImageTokens = outputImageTokens;
        this.audioTokens = audioTokens;
        this.completionAudioTokens = completionAudioTokens;
        this.usageSemantic = usageSemantic;
        this.cost = cost;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public int getTotalTokens() {
        return totalTokens;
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

    public int getImageTokens() {
        return imageTokens;
    }

    public int getAudioTokens() {
        return audioTokens;
    }

    public int getOutputImageTokens() {
        return outputImageTokens;
    }

    public int getCompletionAudioTokens() {
        return completionAudioTokens;
    }

    public String getUsageSemantic() {
        return usageSemantic;
    }

    public java.math.BigDecimal getCost() {
        return cost;
    }

    /** 将协议用量统一转换为阶梯表达式参数来源。 */
    public TieredTokenUsage toTieredTokenUsage(int fallbackPromptTokens) {
        int effectivePromptTokens = promptTokens > 0 ? promptTokens : fallbackPromptTokens;
        return new TieredTokenUsage(
                effectivePromptTokens,
                completionTokens,
                cachedTokens,
                cacheCreationTokens,
                cacheCreation5mTokens,
                cacheCreation1hTokens,
                imageTokens,
                outputImageTokens,
                audioTokens,
                completionAudioTokens,
                "anthropic".equalsIgnoreCase(usageSemantic)
        );
    }
}
