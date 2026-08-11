package com.tingyao.ai.newapi.support.auth.policy;

import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.CasbinRuleEntity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AuthzPolicySnapshot {

    /** Go Casbin allow effect */
    public static final String EFFECT_ALLOW = "allow";

    /** Go Casbin deny effect */
    public static final String EFFECT_DENY = "deny";

    /** 策略是否成功加载 */
    private final boolean available;

    /** subject -> permission -> effect */
    private final Map<String, Map<String, String>> effectsBySubject;

    private AuthzPolicySnapshot(boolean available, Map<String, Map<String, String>> effectsBySubject) {
        this.available = available;
        this.effectsBySubject = effectsBySubject;
    }

    public static AuthzPolicySnapshot unavailable() {
        return new AuthzPolicySnapshot(false, Map.of());
    }

    public static AuthzPolicySnapshot from(List<CasbinRuleEntity> rules) {
        Map<String, Map<String, String>> effects = new LinkedHashMap<>();
        if (rules != null) {
            for (CasbinRuleEntity rule : rules) {
                // 只识别 p 策略行
                collectRule(effects, rule);
            }
        }
        return new AuthzPolicySnapshot(true, Collections.unmodifiableMap(effects));
    }

    public boolean isAvailable() {
        return available;
    }

    public String effect(String subject, AuthzPermissionKey permissionKey) {
        Map<String, String> subjectEffects = effectsBySubject.get(subject);
        if (subjectEffects == null) {
            return "";
        }
        // 空字符串表示无显式策略
        return subjectEffects.getOrDefault(permissionKey.key(), "");
    }

    private static void collectRule(Map<String, Map<String, String>> effects, CasbinRuleEntity rule) {
        if (rule == null || !"p".equals(rule.getPtype()) || isBlank(rule.getV0())
                || isBlank(rule.getV1()) || isBlank(rule.getV2())) {
            // 非完整 p 行不进入快照
            return;
        }
        String effect = isBlank(rule.getV3()) ? EFFECT_ALLOW : rule.getV3();
        if (!EFFECT_ALLOW.equals(effect) && !EFFECT_DENY.equals(effect)) {
            return;
        }
        Map<String, String> subjectEffects = effects.computeIfAbsent(rule.getV0(), key -> new LinkedHashMap<>());
        String permissionKey = rule.getV1() + "." + rule.getV2();
        if (EFFECT_DENY.equals(effect) || !subjectEffects.containsKey(permissionKey)) {
            // 同权限多行时 deny 优先
            subjectEffects.put(permissionKey, effect);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
