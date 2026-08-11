package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import org.springframework.stereotype.Component;

/** 按 Go 的巡检结果签名执行进程内通知抑制。 */
@Component
public class ModelUpdateNotificationSuppressor {

    private static final long SUPPRESS_WINDOW_SECONDS = 86_400L;

    /** 上次发送状态，仅在当前实例内生效。 */
    private long lastNotifiedAt;
    private int lastChangedChannels;
    private int lastFailedChannels;

    public synchronized boolean shouldNotify(long now, int changedChannels, int failedChannels) {
        if (changedChannels <= 0 && failedChannels <= 0) {
            return true;
        }
        boolean sameSignature = lastChangedChannels == changedChannels
                && lastFailedChannels == failedChannels;
        if (lastNotifiedAt > 0L
                && now - lastNotifiedAt < SUPPRESS_WINDOW_SECONDS
                && sameSignature) {
            return false;
        }
        lastNotifiedAt = now;
        lastChangedChannels = changedChannels;
        lastFailedChannels = failedChannels;
        return true;
    }
}
