package com.tingyao.ai.newapi.web.dto.auth;

import lombok.Getter;
import lombok.Setter;

/** 微信账号绑定请求。 */
@Getter
@Setter
public class WeChatBindRequest {

    /** 微信中转服务签发的一次性验证码。 */
    private String code;
}
