package com.tingyao.ai.newapi.web.dto.security;

import lombok.Getter;

/** 安全验证成功后的 session 有效期。 */
@Getter
public class SecureVerificationView {

    /** 是否已完成验证 */
    private final boolean verified;

    /** 验证失效时间（秒级时间戳） */
    private final long expiresAt;

    public SecureVerificationView(boolean verified, long expiresAt) {
        this.verified = verified;
        this.expiresAt = expiresAt;
    }
}
