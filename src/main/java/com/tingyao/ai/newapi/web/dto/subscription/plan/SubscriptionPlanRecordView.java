package com.tingyao.ai.newapi.web.dto.subscription.plan;

public class SubscriptionPlanRecordView {

    private final SubscriptionPlanView plan;

    public SubscriptionPlanRecordView(SubscriptionPlanView plan) {
        this.plan = plan;
    }

    public SubscriptionPlanView getPlan() {
        return plan;
    }
}
