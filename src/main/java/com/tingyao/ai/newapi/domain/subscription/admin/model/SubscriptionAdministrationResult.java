package com.tingyao.ai.newapi.domain.subscription.admin.model;

/** 管理员订阅操作的可选提示信息。 */
public class SubscriptionAdministrationResult {

    private final String message;

    public SubscriptionAdministrationResult(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
