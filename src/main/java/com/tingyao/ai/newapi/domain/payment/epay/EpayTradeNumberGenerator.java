package com.tingyao.ai.newapi.domain.payment.epay;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;

/** 生成与 Go 前缀兼容的易支付本地订单号。 */
@Component
public class EpayTradeNumberGenerator {

    private static final char[] ALPHANUMERIC =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();

    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;

    public EpayTradeNumberGenerator(Clock clock) {
        this.clock = clock;
    }

    public String createTopupTradeNo(Integer userId) {
        return "USR" + userId + "NO" + randomSuffix() + clock.instant().getEpochSecond();
    }

    public String createSubscriptionTradeNo(Integer userId) {
        return "SUBUSR" + userId + "NO" + randomSuffix() + clock.instant().getEpochSecond();
    }

    private String randomSuffix() {
        StringBuilder value = new StringBuilder(6);
        for (int index = 0; index < 6; index++) {
            value.append(ALPHANUMERIC[secureRandom.nextInt(ALPHANUMERIC.length)]);
        }
        return value.toString();
    }
}
