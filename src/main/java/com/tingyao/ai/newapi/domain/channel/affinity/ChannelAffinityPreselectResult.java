package com.tingyao.ai.newapi.domain.channel.affinity;

/**
 * 亲和性预选结果，用于把 cache key / TTL / 预选 channelId 从服务层携带回调用方
 * 骨架期避免引入类似 gin.Context 的运行时上下文对象，改由调用链显式传递
 */
public class ChannelAffinityPreselectResult {

    /** 预选出的 channelId，null 表示未命中缓存 */
    private final Integer preferredChannelId;

    /** 缓存 key，成功路径回写用；为空表示本次未匹配任何规则 */
    private final String cacheKey;

    /** 缓存 TTL 秒 */
    private final int ttlSeconds;

    /** 命中规则名，用于日志与后续统计 */
    private final String ruleName;

    /** 使用分组，用于 usage cache 统计维度 */
    private final String usingGroup;

    /** 亲和值指纹，避免暴露原始 key */
    private final String keyFingerprint;

    /** 命中亲和性规则后失败是否截断普通重试 */
    private final boolean skipRetryOnFailure;

    /** 首轮分发选中的 channelId，供 switch_on_success=false 回写 */
    private final Integer initialSelectedChannelId;

    /** 命中规则携带的参数覆盖模板，交由 ParamOverrideEngine 合并执行 */
    private final Object paramOverrideTemplate;

    private ChannelAffinityPreselectResult(Integer preferredChannelId,
                                           String cacheKey,
                                           int ttlSeconds,
                                           String ruleName,
                                           String usingGroup,
                                           String keyFingerprint,
                                           boolean skipRetryOnFailure,
                                           Integer initialSelectedChannelId,
                                           Object paramOverrideTemplate) {
        this.preferredChannelId = preferredChannelId;
        this.cacheKey = cacheKey;
        this.ttlSeconds = ttlSeconds;
        this.ruleName = ruleName;
        this.usingGroup = usingGroup;
        this.keyFingerprint = keyFingerprint;
        this.skipRetryOnFailure = skipRetryOnFailure;
        this.initialSelectedChannelId = initialSelectedChannelId;
        this.paramOverrideTemplate = paramOverrideTemplate;
    }

    public static ChannelAffinityPreselectResult empty() {
        return new ChannelAffinityPreselectResult(null, null, 0, null, null, null, false, null, null);
    }

    public static ChannelAffinityPreselectResult of(Integer preferredChannelId,
                                                    String cacheKey,
                                                    int ttlSeconds,
                                                    String ruleName) {
        return of(preferredChannelId, cacheKey, ttlSeconds, ruleName, null, null);
    }

    public static ChannelAffinityPreselectResult of(Integer preferredChannelId,
                                                    String cacheKey,
                                                    int ttlSeconds,
                                                    String ruleName,
                                                    String usingGroup,
                                                    String keyFingerprint) {
        return of(preferredChannelId, cacheKey, ttlSeconds, ruleName, usingGroup, keyFingerprint, false);
    }

    public static ChannelAffinityPreselectResult of(Integer preferredChannelId,
                                                    String cacheKey,
                                                    int ttlSeconds,
                                                    String ruleName,
                                                    String usingGroup,
                                                    String keyFingerprint,
                                                    boolean skipRetryOnFailure) {
        return of(preferredChannelId, cacheKey, ttlSeconds, ruleName, usingGroup, keyFingerprint,
                skipRetryOnFailure, null);
    }

    public static ChannelAffinityPreselectResult of(Integer preferredChannelId,
                                                    String cacheKey,
                                                    int ttlSeconds,
                                                    String ruleName,
                                                    String usingGroup,
                                                    String keyFingerprint,
                                                    boolean skipRetryOnFailure,
                                                    Object paramOverrideTemplate) {
        return new ChannelAffinityPreselectResult(
                preferredChannelId, cacheKey, ttlSeconds, ruleName, usingGroup, keyFingerprint,
                skipRetryOnFailure, null, paramOverrideTemplate);
    }

    public ChannelAffinityPreselectResult withInitialSelectedChannelId(Integer initialSelectedChannelId) {
        if (!isMatched() || initialSelectedChannelId == null || initialSelectedChannelId <= 0) {
            return this;
        }
        return new ChannelAffinityPreselectResult(
                preferredChannelId,
                cacheKey,
                ttlSeconds,
                ruleName,
                usingGroup,
                keyFingerprint,
                skipRetryOnFailure,
                initialSelectedChannelId,
                paramOverrideTemplate);
    }

    public boolean isMatched() {
        return cacheKey != null && !cacheKey.isEmpty();
    }

    public boolean hasPreferredChannel() {
        return preferredChannelId != null && preferredChannelId > 0;
    }

    public Integer getPreferredChannelId() {
        return preferredChannelId;
    }

    public String getCacheKey() {
        return cacheKey;
    }

    public int getTtlSeconds() {
        return ttlSeconds;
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

    public boolean isSkipRetryOnFailure() {
        return skipRetryOnFailure;
    }

    public Integer getInitialSelectedChannelId() {
        return initialSelectedChannelId;
    }

    public Object getParamOverrideTemplate() {
        return paramOverrideTemplate;
    }
}
