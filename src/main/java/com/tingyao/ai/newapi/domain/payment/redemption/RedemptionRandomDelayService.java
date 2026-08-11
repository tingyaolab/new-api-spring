package com.tingyao.ai.newapi.domain.payment.redemption;

import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;

/** 保留 Go 兑换前的随机等待，降低兑换码状态被探测的确定性。 */
@Service
public class RedemptionRandomDelayService {

    private static final int MAX_DELAY_MILLIS = 3000;

    public void sleepBeforeRedeem() {
        long delayMillis = ThreadLocalRandom.current().nextLong(MAX_DELAY_MILLIS);
        try {
            Thread.sleep(delayMillis);
        } catch (InterruptedException exception) {
            // 保留中断信号，随后仍由正常兑换校验决定本次结果。
            Thread.currentThread().interrupt();
        }
    }
}
