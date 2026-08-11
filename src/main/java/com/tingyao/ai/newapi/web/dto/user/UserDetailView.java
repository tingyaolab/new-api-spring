package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class UserDetailView extends UserListItemView {

    @JsonProperty("admin_permissions")
    private final Map<String, Map<String, Boolean>> adminPermissions;

    public UserDetailView(Integer id,
                          String username,
                          String displayName,
                          Integer role,
                          Integer status,
                          String userGroup,
                          Integer quota,
                          Integer usedQuota,
                          Integer requestCount,
                          String email,
                          String githubId,
                          String discordId,
                          String oidcId,
                          String wechatId,
                          String telegramId,
                          String linuxDoId,
                          String affCode,
                          Integer affCount,
                          Integer affQuota,
                          Integer affHistoryQuota,
                          Integer inviterId,
                          String setting,
                          String remark,
                          String stripeCustomer,
                          Long createdAt,
                          Long lastLoginAt,
                          Map<String, Map<String, Boolean>> adminPermissions) {
        super(id, username, displayName, role, status, userGroup, quota, usedQuota, requestCount, email, githubId,
                discordId, oidcId, wechatId, telegramId, linuxDoId, affCode, affCount, affQuota, affHistoryQuota,
                inviterId, setting, remark, stripeCustomer, createdAt, lastLoginAt);
        this.adminPermissions = adminPermissions;
    }

    public Map<String, Map<String, Boolean>> getAdminPermissions() {
        return adminPermissions;
    }
}
