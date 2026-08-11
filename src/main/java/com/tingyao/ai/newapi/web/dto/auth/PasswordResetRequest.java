package com.tingyao.ai.newapi.web.dto.auth;

import lombok.Getter;
import lombok.Setter;

/** 密码重置确认请求。 */
@Getter
@Setter
public class PasswordResetRequest {

    /** 接收重置邮件的邮箱。 */
    private String email;

    /** 邮件链接中的一次性 token。 */
    private String token;
}
