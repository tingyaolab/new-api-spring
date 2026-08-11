package com.tingyao.ai.newapi.web.dto.subscription.plan;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 套餐创建与全量更新载荷。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class SubscriptionPlanPayload {

    private Integer id;
    private String title;
    private String subtitle;
    private BigDecimal priceAmount;
    private String currency;
    private String durationUnit;
    private Integer durationValue;
    private Long customSeconds;
    private Boolean enabled;
    private Integer sortOrder;
    private Boolean allowBalancePay;
    private Boolean allowWalletOverflow;
    private String stripePriceId;
    private String creemProductId;
    private String waffoPancakeProductId;
    private Integer maxPurchasePerUser;
    private String upgradeGroup;
    private String downgradeGroup;
    private Long totalAmount;
    private String quotaResetPeriod;
    private Long quotaResetCustomSeconds;
    private Long createdAt;
    private Long updatedAt;
}
