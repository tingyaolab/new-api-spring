package com.tingyao.ai.newapi.domain.subscription.admin.model;

import java.util.List;

/** 手工重置订阅额度后的统计结果。 */
public class SubscriptionResetResult {

    private final Integer planId;
    private final int matchedCount;
    private final int resetCount;
    private final int userCount;
    private final boolean advanceResetTime;
    private final String planTitle;
    private final List<Integer> affectedUserIds;

    public SubscriptionResetResult(Integer planId,
                                   int matchedCount,
                                   int resetCount,
                                   int userCount,
                                   boolean advanceResetTime,
                                   String planTitle,
                                   List<Integer> affectedUserIds) {
        this.planId = planId;
        this.matchedCount = matchedCount;
        this.resetCount = resetCount;
        this.userCount = userCount;
        this.advanceResetTime = advanceResetTime;
        this.planTitle = planTitle;
        this.affectedUserIds = List.copyOf(affectedUserIds);
    }

    public Integer getPlanId() {
        return planId;
    }

    public int getMatchedCount() {
        return matchedCount;
    }

    public int getResetCount() {
        return resetCount;
    }

    public int getUserCount() {
        return userCount;
    }

    public boolean isAdvanceResetTime() {
        return advanceResetTime;
    }

    public String getPlanTitle() {
        return planTitle;
    }

    public List<Integer> getAffectedUserIds() {
        return affectedUserIds;
    }
}
