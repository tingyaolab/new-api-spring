package com.tingyao.ai.newapi.web.dto.auth;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class UserSelfView {

    private final Integer id;
    private final String username;

    @JsonProperty("display_name")
    private final String displayName;

    private final Integer role;
    private final Integer status;
    private final String email;

    @JsonProperty("github_id")
    private final String githubId;

    @JsonProperty("discord_id")
    private final String discordId;

    @JsonProperty("oidc_id")
    private final String oidcId;

    @JsonProperty("wechat_id")
    private final String wechatId;

    @JsonProperty("telegram_id")
    private final String telegramId;

    @JsonProperty("linux_do_id")
    private final String linuxDoId;

    @JsonProperty("group")
    private final String userGroup;
    private final Integer quota;

    @JsonProperty("used_quota")
    private final Integer usedQuota;

    @JsonProperty("request_count")
    private final Integer requestCount;

    @JsonProperty("aff_code")
    private final String affCode;

    @JsonProperty("aff_count")
    private final Integer affCount;

    @JsonProperty("aff_quota")
    private final Integer affQuota;

    @JsonProperty("aff_history_quota")
    private final Integer affHistoryQuota;

    @JsonProperty("inviter_id")
    private final Integer inviterId;
    private final String setting;

    @JsonProperty("stripe_customer")
    private final String stripeCustomer;

    @JsonProperty("sidebar_modules")
    private final String sidebarModules;
    private final Map<String, Object> permissions;

    public UserSelfView(Integer id,
                        String username,
                        String displayName,
                        Integer role,
                        Integer status,
                        String email,
                        String githubId,
                        String discordId,
                        String oidcId,
                        String wechatId,
                        String telegramId,
                        String linuxDoId,
                        String userGroup,
                        Integer quota,
                        Integer usedQuota,
                        Integer requestCount,
                        String affCode,
                        Integer affCount,
                        Integer affQuota,
                        Integer affHistoryQuota,
                        Integer inviterId,
                        String setting,
                        String stripeCustomer,
                        String sidebarModules,
                        Map<String, Object> permissions) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.email = email;
        this.githubId = githubId;
        this.discordId = discordId;
        this.oidcId = oidcId;
        this.wechatId = wechatId;
        this.telegramId = telegramId;
        this.linuxDoId = linuxDoId;
        this.userGroup = userGroup;
        this.quota = quota;
        this.usedQuota = usedQuota;
        this.requestCount = requestCount;
        this.affCode = affCode;
        this.affCount = affCount;
        this.affQuota = affQuota;
        this.affHistoryQuota = affHistoryQuota;
        this.inviterId = inviterId;
        this.setting = setting;
        this.stripeCustomer = stripeCustomer;
        this.sidebarModules = sidebarModules;
        this.permissions = permissions;
    }

    public Integer getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Integer getRole() {
        return role;
    }

    public Integer getStatus() {
        return status;
    }

    public String getEmail() {
        return email;
    }

    public String getGithubId() {
        return githubId;
    }

    public String getDiscordId() {
        return discordId;
    }

    public String getOidcId() {
        return oidcId;
    }

    public String getWechatId() {
        return wechatId;
    }

    public String getTelegramId() {
        return telegramId;
    }

    public String getLinuxDoId() {
        return linuxDoId;
    }

    public String getUserGroup() {
        return userGroup;
    }

    public Integer getQuota() {
        return quota;
    }

    public Integer getUsedQuota() {
        return usedQuota;
    }

    public Integer getRequestCount() {
        return requestCount;
    }

    public String getAffCode() {
        return affCode;
    }

    public Integer getAffCount() {
        return affCount;
    }

    public Integer getAffQuota() {
        return affQuota;
    }

    public Integer getAffHistoryQuota() {
        return affHistoryQuota;
    }

    public Integer getInviterId() {
        return inviterId;
    }

    public String getSetting() {
        return setting;
    }

    public String getStripeCustomer() {
        return stripeCustomer;
    }

    public String getSidebarModules() {
        return sidebarModules;
    }

    public Map<String, Object> getPermissions() {
        return permissions;
    }
}
