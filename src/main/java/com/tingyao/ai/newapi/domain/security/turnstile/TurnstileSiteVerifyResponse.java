package com.tingyao.ai.newapi.domain.security.turnstile;

import lombok.Getter;
import lombok.Setter;

/** Cloudflare siteverify 的最小响应字段。 */
@Getter
@Setter
public class TurnstileSiteVerifyResponse {

    /** token 是否通过校验 */
    private boolean success;
}
