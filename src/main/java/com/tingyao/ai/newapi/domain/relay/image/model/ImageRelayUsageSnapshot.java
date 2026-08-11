package com.tingyao.ai.newapi.domain.relay.image.model;

import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;

/** 图片响应映射后的输出数量与 token 用量。 */
public class ImageRelayUsageSnapshot {

    private final int generatedImageCount;
    private final RelayUsageSnapshot tokenUsage;

    public ImageRelayUsageSnapshot(int generatedImageCount, RelayUsageSnapshot tokenUsage) {
        this.generatedImageCount = generatedImageCount;
        this.tokenUsage = tokenUsage;
    }

    public int getGeneratedImageCount() {
        return generatedImageCount;
    }

    public int getPromptTokens() {
        return tokenUsage.getPromptTokens();
    }

    public int getCompletionTokens() {
        return tokenUsage.getCompletionTokens();
    }

    public RelayUsageSnapshot getTokenUsage() {
        return tokenUsage;
    }
}
