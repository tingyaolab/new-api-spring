package com.tingyao.ai.newapi.domain.subscription.self;

import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingPreference;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;

import java.util.List;

/** 当前用户订阅聚合查询结果。 */
public class SubscriptionSelfResult {

    private final BillingFundingPreference billingPreference;
    private final List<UserSubscriptionEntity> activeSubscriptions;
    private final List<UserSubscriptionEntity> allSubscriptions;

    public SubscriptionSelfResult(BillingFundingPreference billingPreference,
                                  List<UserSubscriptionEntity> activeSubscriptions,
                                  List<UserSubscriptionEntity> allSubscriptions) {
        this.billingPreference = billingPreference;
        this.activeSubscriptions = activeSubscriptions;
        this.allSubscriptions = allSubscriptions;
    }

    public BillingFundingPreference getBillingPreference() {
        return billingPreference;
    }

    public List<UserSubscriptionEntity> getActiveSubscriptions() {
        return activeSubscriptions;
    }

    public List<UserSubscriptionEntity> getAllSubscriptions() {
        return allSubscriptions;
    }
}
