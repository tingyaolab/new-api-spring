package com.tingyao.ai.newapi.domain.auth.oauth.provider.model;

import java.util.Map;

/** 标准 OAuth provider 返回的归一化用户信息。 */
public class OAuthUserInfo {

    private final String providerUserId;
    private final String username;
    private final String displayName;
    private final String email;
    private final Map<String, Object> extra;

    public OAuthUserInfo(String providerUserId,
                         String username,
                         String displayName,
                         String email,
                         Map<String, Object> extra) {
        this.providerUserId = providerUserId;
        this.username = username;
        this.displayName = displayName;
        this.email = email;
        this.extra = extra == null ? Map.of() : Map.copyOf(extra);
    }

    public String providerUserId() {
        return providerUserId;
    }

    public String username() {
        return username;
    }

    public String displayName() {
        return displayName;
    }

    public String email() {
        return email;
    }

    public Map<String, Object> extra() {
        return extra;
    }

    public String legacyId() {
        Object value = extra.get("legacy_id");
        return value instanceof String stringValue ? stringValue : "";
    }
}
