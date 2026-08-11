package com.tingyao.ai.newapi.web.dto.token;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class TokenUpdateRequest {

    @NotNull(message = "id must not be null")
    private Integer id;

    @Size(max = 50, message = "name length must be less than or equal to 50")
    private String name;

    private Integer status;

    @JsonProperty("expired_time")
    private Long expiredTime;

    @JsonProperty("remain_quota")
    private Integer remainQuota;

    @JsonProperty("unlimited_quota")
    private Boolean unlimitedQuota;

    @JsonProperty("model_limits_enabled")
    private Boolean modelLimitsEnabled;

    @JsonProperty("model_limits")
    private String modelLimits;

    @JsonProperty("allow_ips")
    private String allowIps;

    @JsonProperty("group")
    private String tokenGroup;

    @JsonProperty("cross_group_retry")
    private Boolean crossGroupRetry;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getExpiredTime() {
        return expiredTime;
    }

    public void setExpiredTime(Long expiredTime) {
        this.expiredTime = expiredTime;
    }

    public Integer getRemainQuota() {
        return remainQuota;
    }

    public void setRemainQuota(Integer remainQuota) {
        this.remainQuota = remainQuota;
    }

    public Boolean getUnlimitedQuota() {
        return unlimitedQuota;
    }

    public void setUnlimitedQuota(Boolean unlimitedQuota) {
        this.unlimitedQuota = unlimitedQuota;
    }

    public Boolean getModelLimitsEnabled() {
        return modelLimitsEnabled;
    }

    public void setModelLimitsEnabled(Boolean modelLimitsEnabled) {
        this.modelLimitsEnabled = modelLimitsEnabled;
    }

    public String getModelLimits() {
        return modelLimits;
    }

    public void setModelLimits(String modelLimits) {
        this.modelLimits = modelLimits;
    }

    public String getAllowIps() {
        return allowIps;
    }

    public void setAllowIps(String allowIps) {
        this.allowIps = allowIps;
    }

    public String getTokenGroup() {
        return tokenGroup;
    }

    public void setTokenGroup(String tokenGroup) {
        this.tokenGroup = tokenGroup;
    }

    public Boolean getCrossGroupRetry() {
        return crossGroupRetry;
    }

    public void setCrossGroupRetry(Boolean crossGroupRetry) {
        this.crossGroupRetry = crossGroupRetry;
    }
}
