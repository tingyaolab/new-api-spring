package com.tingyao.ai.newapi.domain.notification.enums;

/** 用户设置中支持的通知发送方式。 */
public enum NotificationMethod {

    EMAIL("email"),
    WEBHOOK("webhook"),
    BARK("bark"),
    GOTIFY("gotify");

    private final String value;

    NotificationMethod(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    /** 读取旧设置时，未知或空值按 Go 默认回退邮件。 */
    public static NotificationMethod resolve(String value) {
        for (NotificationMethod notificationMethod : values()) {
            if (notificationMethod.value.equals(value)) {
                return notificationMethod;
            }
        }
        return EMAIL;
    }

    public static boolean isSupported(String value) {
        for (NotificationMethod notificationMethod : values()) {
            if (notificationMethod.value.equals(value)) {
                return true;
            }
        }
        return false;
    }
}
