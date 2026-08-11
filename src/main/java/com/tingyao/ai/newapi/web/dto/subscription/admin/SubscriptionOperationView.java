package com.tingyao.ai.newapi.web.dto.subscription.admin;

/** 管理员订阅操作的可选提示响应。 */
public class SubscriptionOperationView {

    private final String message;

    public SubscriptionOperationView(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
