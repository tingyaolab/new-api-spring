package com.tingyao.ai.newapi.domain.log.audit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuditActionResolverTest {

    private final AdminAuditActionResolver actionResolver = new AdminAuditActionResolver();

    @Test
    void resolveUsesDedicatedActionsForAdministratorSubscriptionOperations() {
        assertThat(actionResolver.resolve("DELETE", "/api/user/{id}"))
                .isEqualTo("user.delete");
        assertThat(actionResolver.resolve("DELETE", "/api/user/{id}/2fa"))
                .isEqualTo("user.2fa_disable");
        assertThat(actionResolver.resolve("POST", "/api/subscription/admin/bind"))
                .isEqualTo("subscription.bind");
        assertThat(actionResolver.resolve("POST", "/api/subscription/admin/users/{id}/subscriptions/reset"))
                .isEqualTo("subscription.user_plan_reset");
        assertThat(actionResolver.resolve("POST", "/api/subscription/admin/plans/{id}/subscriptions/reset"))
                .isEqualTo("subscription.plan_reset");
        assertThat(actionResolver.resolve("POST", "/api/subscription/admin/user_subscriptions/{id}/invalidate"))
                .isEqualTo("subscription.user_invalidate");
        assertThat(actionResolver.resolve("DELETE", "/api/subscription/admin/user_subscriptions/{id}"))
                .isEqualTo("subscription.user_delete");
    }
}
