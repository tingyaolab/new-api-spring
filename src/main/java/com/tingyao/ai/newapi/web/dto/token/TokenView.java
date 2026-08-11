package com.tingyao.ai.newapi.web.dto.token;

import com.fasterxml.jackson.annotation.JsonProperty;

public class TokenView {

    private final Integer id;

    @JsonProperty("user_id")
    private final Integer userId;

    private final String key;
    private final Integer status;
    private final String name;

    @JsonProperty("created_time")
    private final Long createdTime;

    @JsonProperty("accessed_time")
    private final Long accessedTime;

    @JsonProperty("expired_time")
    private final Long expiredTime;

    @JsonProperty("remain_quota")
    private final Integer remainQuota;

    @JsonProperty("unlimited_quota")
    private final Boolean unlimitedQuota;

    @JsonProperty("used_quota")
    private final Integer usedQuota;

    @JsonProperty("model_limits_enabled")
    private final Boolean modelLimitsEnabled;

    @JsonProperty("model_limits")
    private final String modelLimits;

    @JsonProperty("allow_ips")
    private final String allowIps;

    @JsonProperty("group")
    private final String tokenGroup;

    @JsonProperty("cross_group_retry")
    private final Boolean crossGroupRetry;

    public TokenView(Integer id,
                     Integer userId,
                     String key,
                     Integer status,
                     String name,
                     Long createdTime,
                     Long accessedTime,
                     Long expiredTime,
                     Integer remainQuota,
                     Boolean unlimitedQuota,
                     Integer usedQuota,
                     Boolean modelLimitsEnabled,
                     String modelLimits,
                     String allowIps,
                     String tokenGroup,
                     Boolean crossGroupRetry) {
        this.id = id;
        this.userId = userId;
        this.key = key;
        this.status = status;
        this.name = name;
        this.createdTime = createdTime;
        this.accessedTime = accessedTime;
        this.expiredTime = expiredTime;
        this.remainQuota = remainQuota;
        this.unlimitedQuota = unlimitedQuota;
        this.usedQuota = usedQuota;
        this.modelLimitsEnabled = modelLimitsEnabled;
        this.modelLimits = modelLimits;
        this.allowIps = allowIps;
        this.tokenGroup = tokenGroup;
        this.crossGroupRetry = crossGroupRetry;
    }

    public Integer getId() {
        return id;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getKey() {
        return key;
    }

    public Integer getStatus() {
        return status;
    }

    public String getName() {
        return name;
    }

    public Long getCreatedTime() {
        return createdTime;
    }

    public Long getAccessedTime() {
        return accessedTime;
    }

    public Long getExpiredTime() {
        return expiredTime;
    }

    public Integer getRemainQuota() {
        return remainQuota;
    }

    public Boolean getUnlimitedQuota() {
        return unlimitedQuota;
    }

    public Integer getUsedQuota() {
        return usedQuota;
    }

    public Boolean getModelLimitsEnabled() {
        return modelLimitsEnabled;
    }

    public String getModelLimits() {
        return modelLimits;
    }

    public String getAllowIps() {
        return allowIps;
    }

    public String getTokenGroup() {
        return tokenGroup;
    }

    public Boolean getCrossGroupRetry() {
        return crossGroupRetry;
    }
}
