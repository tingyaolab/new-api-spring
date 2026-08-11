package com.tingyao.ai.newapi.web.dto.auth;

import lombok.Getter;
import lombok.Setter;

/** OAuth 账号邮箱绑定请求。 */
@Getter
@Setter
public class OAuthEmailBindRequest {

    /** 待绑定邮箱 */
    private String email;

    /** purpose=v 的邮箱验证码 */
    private String code;
}
