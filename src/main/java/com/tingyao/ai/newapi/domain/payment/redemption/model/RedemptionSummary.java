package com.tingyao.ai.newapi.domain.payment.redemption.model;

/** 兑换码对外查询所需的稳定字段。 */
public class RedemptionSummary {

    private final Integer id;
    private final Integer userId;
    private final String key;
    private final Integer status;
    private final String name;
    private final Integer quota;
    private final Long createdTime;
    private final Long redeemedTime;
    private final Integer usedUserId;
    private final Long expiredTime;

    public RedemptionSummary(Integer id,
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
