package com.tingyao.ai.newapi.web.dto.redemption;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 兑换码接口返回的前端字段。 */
public class RedemptionView {

    private final Integer id;

    @JsonProperty("user_id")
    private final Integer userId;

    private final String key;
    private final Integer status;
    private final String name;
    private final Integer quota;

    @JsonProperty("created_time")
    private final Long createdTime;

    @JsonProperty("redeemed_time")
    private final Long redeemedTime;

    @JsonProperty("used_user_id")
    private final Integer usedUserId;

    @JsonProperty("expired_time")
    private final Long expiredTime;

    public RedemptionView(Integer id,
                          Integer userId,
                          String key,
                          Integer status,
                          String name,
                          Integer quota,
                          Long createdTime,
                          Long redeemedTime,
                          Integer usedUserId,
                          Long expiredTime) {
        this.id = id;
        this.userId = userId;
        this.key = key;
        this.status = status;
        this.name = name;
        this.quota = quota;
        this.createdTime = createdTime;
        this.redeemedTime = redeemedTime;
        this.usedUserId = usedUserId;
        this.expiredTime = expiredTime;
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

    public Integer getQuota() {
        return quota;
    }

    public Long getCreatedTime() {
        return createdTime;
    }

    public Long getRedeemedTime() {
        return redeemedTime;
    }

    public Integer getUsedUserId() {
        return usedUserId;
    }

    public Long getExpiredTime() {
        return expiredTime;
    }
}
