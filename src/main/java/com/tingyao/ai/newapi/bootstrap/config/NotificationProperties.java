package com.tingyao.ai.newapi.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 用户通知频控配置，对齐 Go 环境变量默认值。 */
@ConfigurationProperties(prefix = "newapi.notification")
public class NotificationProperties {

    /** 同一用户同一事件在窗口内的最大通知次数。 */
    private int limitCount = 2;

    /** 通知频控窗口分钟数。 */
    private int limitDurationMinutes = 10;

    public int getLimitCount() {
        return limitCount;
    }

    public void setLimitCount(int limitCount) {
        this.limitCount = limitCount;
    }

    public int getLimitDurationMinutes() {
        return limitDurationMinutes;
    }

    public void setLimitDurationMinutes(int limitDurationMinutes) {
        this.limitDurationMinutes = limitDurationMinutes;
    }
}
