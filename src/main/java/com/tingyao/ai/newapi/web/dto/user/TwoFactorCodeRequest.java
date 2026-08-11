package com.tingyao.ai.newapi.web.dto.user;

import lombok.Getter;
import lombok.Setter;

/** 2FA 验证码或备用码请求。 */
@Getter
@Setter
public class TwoFactorCodeRequest {

    /** 六位 TOTP 或备用码 */
    private String code;
}
