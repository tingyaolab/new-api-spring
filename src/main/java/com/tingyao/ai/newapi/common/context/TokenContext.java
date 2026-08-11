package com.tingyao.ai.newapi.common.context;

public class TokenContext {

    private final Integer tokenId;
    private final Integer userId;
    private final String tokenName;
    private final Integer remainQuota;
    private final Integer usedQuota;
    private final boolean unlimitedQuota;
    private final boolean modelLimitsEnabled;
    private final String modelLimits;
    private final String userGroup;
    private final String tokenGroup;
    private final boolean crossGroupRetry;
    private final Integer specificChannelId;
    private final long expiredTime;
    private final boolean readOnly;

    public TokenContext(Integer tokenId,
                        Integer userId,
                        String tokenName,
                        Integer remainQuota,
                        Integer usedQuota,
                        boolean unlimitedQuota,
                        boolean modelLimitsEnabled,
                        String modelLimits,
                        String tokenGroup,
                        boolean crossGroupRetry,
                        Integer specificChannelId,
                        long expiredTime,
                        boolean readOnly) {
        this(tokenId, userId, tokenName, remainQuota, usedQuota, unlimitedQuota, modelLimitsEnabled, modelLimits,
                null, tokenGroup, crossGroupRetry, specificChannelId, expiredTime, readOnly);
    }

    public TokenContext(Integer tokenId,
                        Integer userId,
                        String tokenName,
                        Integer remainQuota,
                        Integer usedQuota,
                        boolean unlimitedQuota,
                        boolean modelLimitsEnabled,
                        String modelLimits,
                        String userGroup,
                        String tokenGroup,
                        boolean crossGroupRetry,
                        Integer specificChannelId,
                        long expiredTime,
                        boolean readOnly) {
        this.tokenId = tokenId;
        this.userId = userId;
        this.tokenName = tokenName;
        this.remainQuota = remainQuota;
        this.usedQuota = usedQuota;
        this.unlimitedQuota = unlimitedQuota;
        this.modelLimitsEnabled = modelLimitsEnabled;
        this.modelLimits = modelLimits;
        this.userGroup = userGroup;
        this.tokenGroup = tokenGroup;
        this.crossGroupRetry = crossGroupRetry;
        this.specificChannelId = specificChannelId;
        this.expiredTime = expiredTime;
        this.readOnly = readOnly;
    }

    public Integer getTokenId() {
        return tokenId;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getTokenName() {
        return tokenName;
    }

    public Integer getRemainQuota() {
        return remainQuota;
    }

    public Integer getUsedQuota() {
        return usedQuota;
    }

    public boolean isUnlimitedQuota() {
        return unlimitedQuota;
    }

    public boolean isModelLimitsEnabled() {
        return modelLimitsEnabled;
    }

    public String getModelLimits() {
        return modelLimits;
    }

    public String getUserGroup() {
        return userGroup;
    }

    public String getTokenGroup() {
        return tokenGroup;
    }

    public boolean isCrossGroupRetry() {
        return crossGroupRetry;
    }

    public Integer getSpecificChannelId() {
        return specificChannelId;
    }

    public long getExpiredTime() {
        return expiredTime;
    }

    public boolean isReadOnly() {
        return readOnly;
    }
}
