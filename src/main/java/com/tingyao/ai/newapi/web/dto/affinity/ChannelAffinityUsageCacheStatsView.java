package com.tingyao.ai.newapi.web.dto.affinity;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 亲和 usage cache 统计视图
 */
public class ChannelAffinityUsageCacheStatsView {

    @JsonProperty("rule_name")
    private final String ruleName;

    @JsonProperty("using_group")
    private final String usingGroup;

    @JsonProperty("key_fp")
    private final String keyFingerprint;

    @JsonProperty("cached_token_rate_mode")
    private final String cachedTokenRateMode;

    private final long hit;
    private final long total;

    @JsonProperty("window_seconds")
    private final long windowSeconds;

    @JsonProperty("prompt_tokens")
    private final long promptTokens;

    @JsonProperty("completion_tokens")
    private final long completionTokens;

    @JsonProperty("total_tokens")
    private final long totalTokens;

    @JsonProperty("cached_tokens")
    private final long cachedTokens;

    @JsonProperty("prompt_cache_hit_tokens")
    private final long promptCacheHitTokens;

    @JsonProperty("last_seen_at")
    private final long lastSeenAt;

    public ChannelAffinityUsageCacheStatsView(String ruleName, String usingGroup, String keyFingerprint) {
        this(ruleName, usingGroup, keyFingerprint, "", 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);
    }

    public ChannelAffinityUsageCacheStatsView(String ruleName,
                                              String usingGroup,
                                              String keyFingerprint,
                                              String cachedTokenRateMode,
                                              long hit,
                                              long total,
                                              long windowSeconds,
                                              long promptTokens,
                                              long completionTokens,
                                              long totalTokens,
                                              long cachedTokens,
                                              long promptCacheHitTokens,
                                              long lastSeenAt) {
        this.ruleName = ruleName;
        this.usingGroup = usingGroup;
        this.keyFingerprint = keyFingerprint;
        this.cachedTokenRateMode = cachedTokenRateMode;
        this.hit = hit;
        this.total = total;
        this.windowSeconds = windowSeconds;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = totalTokens;
        this.cachedTokens = cachedTokens;
        this.promptCacheHitTokens = promptCacheHitTokens;
        this.lastSeenAt = lastSeenAt;
    }

    public String getRuleName() {
        return ruleName;
    }

    public String getUsingGroup() {
        return usingGroup;
    }

    public String getKeyFingerprint() {
        return keyFingerprint;
    }

    public String getCachedTokenRateMode() {
        return cachedTokenRateMode;
    }

    public long getHit() {
        return hit;
    }

    public long getTotal() {
        return total;
    }

    public long getWindowSeconds() {
        return windowSeconds;
    }

    public long getPromptTokens() {
        return promptTokens;
    }

    public long getCompletionTokens() {
        return completionTokens;
    }

    public long getTotalTokens() {
        return totalTokens;
    }

    public long getCachedTokens() {
        return cachedTokens;
    }

    public long getPromptCacheHitTokens() {
        return promptCacheHitTokens;
    }

    public long getLastSeenAt() {
        return lastSeenAt;
    }
}
