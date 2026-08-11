package com.tingyao.ai.newapi.domain.log.audit;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resolves stable frontend-facing audit actions without inspecting request bodies.
 * Unregistered routes retain the Go-compatible generic fallback.
 */
@Component
public class AdminAuditActionResolver {

    public static final String GENERIC_ACTION = "generic";

    private final Map<String, String> actionByRoute = new LinkedHashMap<>();

    public AdminAuditActionResolver() {
        register("POST", "/api/channel", "channel.create");
        register("PUT", "/api/channel", "channel.update");
        register("POST", "/api/channel/{id}/status", "channel.status_update");
        register("POST", "/api/channel/status/batch", "channel.status_update_batch");
        register("DELETE", "/api/channel/{id}", "channel.delete");
        register("POST", "/api/channel/batch", "channel.delete_batch");
        register("DELETE", "/api/channel/disabled", "channel.delete_disabled");
        register("POST", "/api/channel/upstream_updates/detect_all", "channel.upstream_detect_all");
        register("POST", "/api/channel/upstream_updates/apply", "channel.upstream_apply");
        register("POST", "/api/channel/upstream_updates/apply_all", "channel.upstream_apply_all");

        register("POST", "/api/user", "user.create");
        register("PUT", "/api/user", "user.update");
        register("POST", "/api/user/manage", "user.manage");
        register("DELETE", "/api/user/{id}", "user.delete");
        register("DELETE", "/api/user/{id}/reset_passkey", "user.reset_passkey");
        register("DELETE", "/api/user/{id}/2fa", "user.2fa_disable");
        register("POST", "/api/user/topup/complete", "topup.mock_complete");

        register("POST", "/api/redemption", "redemption.create");
        register("PUT", "/api/redemption", "redemption.update");
        register("DELETE", "/api/redemption/{id}", "redemption.delete");
        register("DELETE", "/api/redemption/invalid", "redemption.delete_invalid");

        register("POST", "/api/subscription/admin/plans", "subscription.plan_create");
        register("PUT", "/api/subscription/admin/plans/{id}", "subscription.plan_update");
        register("PATCH", "/api/subscription/admin/plans/{id}", "subscription.plan_status_update");
        register("POST", "/api/subscription/admin/complete", "subscription.mock_complete");
        register("POST", "/api/subscription/admin/bind", "subscription.bind");
        register("POST", "/api/subscription/admin/users/{id}/subscriptions", "subscription.user_create");
        register("POST", "/api/subscription/admin/users/{id}/subscriptions/reset", "subscription.user_plan_reset");
        register("POST", "/api/subscription/admin/plans/{id}/subscriptions/reset", "subscription.plan_reset");
        register("POST", "/api/subscription/admin/user_subscriptions/{id}/invalidate", "subscription.user_invalidate");
        register("DELETE", "/api/subscription/admin/user_subscriptions/{id}", "subscription.user_delete");

        register("PUT", "/api/option", "option.update");
        register("DELETE", "/api/option/channel_affinity_cache", "option.clear_affinity_cache");
        register("POST", "/api/option/payment_compliance", "option.payment_compliance");
        register("POST", "/api/option/rest_model_ratio", "option.reset_ratio");

        register("POST", "/api/vendors", "vendor.create");
        register("PUT", "/api/vendors", "vendor.update");
        register("DELETE", "/api/vendors/{id}", "vendor.delete");
        register("POST", "/api/models", "model.create");
        register("PUT", "/api/models", "model.update");
        register("DELETE", "/api/models/{id}", "model.delete");

        register("DELETE", "/api/performance/disk_cache", "performance.clear_disk_cache");
        register("POST", "/api/performance/gc", "performance.gc");
        register("DELETE", "/api/performance/logs", "performance.clear_logs");
        register("DELETE", "/api/log", "log.clear");
    }

    public String resolve(String method, String route) {
        // Trailing-slash variants share one catalog entry.
        return actionByRoute.getOrDefault(method + " " + normalizeRoute(route), GENERIC_ACTION);
    }

    private void register(String method, String route, String action) {
        actionByRoute.put(method + " " + normalizeRoute(route), action);
    }

    private String normalizeRoute(String route) {
        if (route == null || route.isBlank() || "/".equals(route)) {
            return "/";
        }
        return route.endsWith("/") ? route.substring(0, route.length() - 1) : route;
    }
}
