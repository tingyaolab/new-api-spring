package com.tingyao.ai.newapi.web.dto.subscription.self;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** 用户订阅实例的 Go 等价响应字段。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class UserSubscriptionView {

    private Integer id;
    private Integer userId;
    private Integer planId;
    private Long amountTotal;
    private Long amountUsed;
    private Long startTime;
    private Long endTime;
    private String status;
    private String source;
    private Long lastResetTime;
    private Long nextResetTime;
    private String upgradeGroup;
    private String prevUserGroup;
    private String downgradeGroup;
    private Boolean allowWalletOverflow;
    private Long createdAt;
    private Long updatedAt;
}
