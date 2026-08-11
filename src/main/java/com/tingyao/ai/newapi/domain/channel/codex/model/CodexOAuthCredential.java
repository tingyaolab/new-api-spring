package com.tingyao.ai.newapi.domain.channel.codex.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Codex 渠道 OAuth 密钥的持久化结构。 */
public class CodexOAuthCredential {

    /** OpenID 令牌。 */
    @JsonProperty("id_token")
    private String idToken;

    /** 上游访问令牌。 */
    @JsonProperty("access_token")
    private String accessToken;

    /** 上游刷新令牌。 */
    @JsonProperty("refresh_token")
    private String refreshToken;

    /** ChatGPT 账户标识。 */
    @JsonProperty("account_id")
    private String accountId;

    /** 最近刷新时间。 */
    @JsonProperty("last_refresh")
    private String lastRefresh;

    /** 账户邮箱。 */
    private String email;

    /** 凭证类型。 */
    private String type;

    /** 令牌过期时间。 */
    private String expired;

    public String getIdToken() {
        return idToken;
    }

    public void setIdToken(String idToken) {
        this.idToken = idToken;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public String getAccountId() {
        return accountId;
    }

    public void setAccountId(String accountId) {
        this.accountId = accountId;
    }

    public String getLastRefresh() {
        return lastRefresh;
    }

    public void setLastRefresh(String lastRefresh) {
        this.lastRefresh = lastRefresh;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getExpired() {
        return expired;
    }

    public void setExpired(String expired) {
        this.expired = expired;
    }
}
