package com.tingyao.ai.newapi.domain.security.verification;

/** 安全验证 session 的可用状态。 */
public enum VerificationSessionState {
    VERIFIED,
    REQUIRED,
    INVALID,
    EXPIRED
}
