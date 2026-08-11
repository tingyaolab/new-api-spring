package com.tingyao.ai.newapi.web.dto.subscription.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;

/** 手工订阅额度重置统计响应。 */
@Getter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class SubscriptionResetView {

    private final Integer planId;
    private final int matchedCount;
    private final int resetCount;
    private final int userCount;
    private final boolean advanceResetTime;

    public SubscriptionResetView(Integer planId,
                                 int matchedCount,
                                 int resetCount,
                                 int userCount,
                                 boolean advanceResetTime) {
        this.planId = planId;
        this.matchedCount = matchedCount;
        this.resetCount = resetCount;
        this.userCount = userCount;
        this.advanceResetTime = advanceResetTime;
    }
}
