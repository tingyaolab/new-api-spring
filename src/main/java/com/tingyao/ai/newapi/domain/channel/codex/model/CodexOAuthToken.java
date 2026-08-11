package com.tingyao.ai.newapi.domain.channel.codex.model;

/** Codex OAuth 刷新接口返回的必要令牌字段。 */
public class CodexOAuthToken {

    /** 新访问令牌。 */
    private final String accessToken;

    /** 新刷新令牌。 */
    private final String refreshToken;

    /** 有效时长，单位为秒。 */
    private final long expiresIn;

    public CodexOAuthToken(String accessToken, String refreshToken, long expiresIn) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresIn = expiresIn;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public long getExpiresIn() {
        return expiresIn;
    }
}
