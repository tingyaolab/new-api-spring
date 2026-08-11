package com.tingyao.ai.newapi.domain.security.turnstile;

/** 封装 Cloudflare Turnstile 的远程校验边界。 */
public interface TurnstileVerificationClient {

    boolean verify(String secretKey, String token, String clientIp);
}
