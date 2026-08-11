package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;

public class UserListItemView {

    private final Integer id;
    private final String username;

    @JsonProperty("display_name")
    private final String displayName;

    private final Integer role;
    private final Integer status;

    @JsonProperty("group")
    private final String userGroup;

    private final Integer quota;

    @JsonProperty("used_quota")
    private final Integer usedQuota;

    @JsonProperty("request_count")
    private final Integer requestCount;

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
    private final String remark;

    @JsonProperty("stripe_customer")
    private final String stripeCustomer;

    @JsonProperty("created_at")
    private final Long createdAt;

    @JsonProperty("last_login_at")
    private final Long lastLoginAt;

    public UserListItemView(Integer id,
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
                            Long lastLoginAt) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.userGroup = userGroup;
        this.quota = quota;
        this.usedQuota = usedQuota;
        this.requestCount = requestCount;
        this.email = email;
        this.githubId = githubId;
        this.discordId = discordId;
        this.oidcId = oidcId;
        this.wechatId = wechatId;
        this.telegramId = telegramId;
        this.linuxDoId = linuxDoId;
        this.affCode = affCode;
        this.affCount = affCount;
        this.affQuota = affQuota;
        this.affHistoryQuota = affHistoryQuota;
        this.inviterId = inviterId;
        this.setting = setting;
        this.remark = remark;
        this.stripeCustomer = stripeCustomer;
        this.createdAt = createdAt;
        this.lastLoginAt = lastLoginAt;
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

    public String getRemark() {
        return remark;
    }

    public String getStripeCustomer() {
        return stripeCustomer;
    }

    public Long getCreatedAt() {
        return createdAt;
    }

    public Long getLastLoginAt() {
        return lastLoginAt;
    }
}
