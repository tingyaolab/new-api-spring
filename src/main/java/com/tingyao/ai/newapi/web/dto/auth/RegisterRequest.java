package com.tingyao.ai.newapi.web.dto.auth;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 公开密码注册请求。 */
public class RegisterRequest {

    /** 用户名。 */
    private String username;

    /** 原始密码。 */
    private String password;

    /** 邮箱。 */
    private String email;

    /** 邮箱验证码。 */
    @JsonProperty("verification_code")
    private String verificationCode;

    /** 邀请人邀请码。 */
    @JsonProperty("aff_code")
    private String affiliateCode;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public void setVerificationCode(String verificationCode) {
        this.verificationCode = verificationCode;
    }

    public String getAffiliateCode() {
        return affiliateCode;
    }

    public void setAffiliateCode(String affiliateCode) {
        this.affiliateCode = affiliateCode;
    }
}
