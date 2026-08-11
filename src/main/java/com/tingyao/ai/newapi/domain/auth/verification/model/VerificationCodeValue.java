package com.tingyao.ai.newapi.domain.auth.verification.model;

/** 进程内验证码及其签发时间。 */
public class VerificationCodeValue {

    /** 验证码内容。 */
    private final String code;

    /** 签发 Unix 秒。 */
    private final long createdAt;

    public VerificationCodeValue(String code, long createdAt) {
        this.code = code;
        this.createdAt = createdAt;
    }

    public String getCode() {
        return code;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
