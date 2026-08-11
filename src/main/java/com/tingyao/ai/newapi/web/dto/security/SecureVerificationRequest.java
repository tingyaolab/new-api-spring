package com.tingyao.ai.newapi.web.dto.security;

import lombok.Getter;
import lombok.Setter;

/** 通用安全验证提交参数。 */
@Getter
@Setter
public class SecureVerificationRequest {

    /** 验证方式：2fa 或 passkey */
    private String method;

    /** 2FA 验证码或备用码 */
    private String code;
}
