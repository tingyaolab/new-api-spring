package com.tingyao.ai.newapi.domain.notification.model;

import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;

/** 从用户 Setting JSON 解析出的通知配置。 */
public class UserNotificationSettings {

    /** 发送方式。 */
    private final NotificationMethod notificationMethod;

    /** 额度预警阈值。 */
    private final int quotaWarningThreshold;

    /** 邮件和 Webhook 通道配置。 */
    private final String notificationEmail;
    private final String webhookUrl;
    private final String webhookSecret;

    /** Bark 与 Gotify 通道配置。 */
    private final String barkUrl;
    private final String gotifyUrl;
    private final String gotifyToken;
    private final int gotifyPriority;

    /** 仅管理员可编辑的上游模型更新提醒开关。 */
    private final boolean upstreamModelUpdateNotifyEnabled;

    public UserNotificationSettings(NotificationMethod notificationMethod,
                                    int quotaWarningThreshold,
                                    String notificationEmail,
                                    String webhookUrl,
                                    String webhookSecret,
                                    String barkUrl,
                                    String gotifyUrl,
                                    String gotifyToken,
                                    int gotifyPriority,
                                    boolean upstreamModelUpdateNotifyEnabled) {
        this.notificationMethod = notificationMethod;
        this.quotaWarningThreshold = quotaWarningThreshold;
        this.notificationEmail = notificationEmail;
        this.webhookUrl = webhookUrl;
        this.webhookSecret = webhookSecret;
        this.barkUrl = barkUrl;
        this.gotifyUrl = gotifyUrl;
        this.gotifyToken = gotifyToken;
        this.gotifyPriority = gotifyPriority;
        this.upstreamModelUpdateNotifyEnabled = upstreamModelUpdateNotifyEnabled;
    }

    public NotificationMethod getNotificationMethod() {
        return notificationMethod;
    }

    public int getQuotaWarningThreshold() {
        return quotaWarningThreshold;
    }

    public String getNotificationEmail() {
        return notificationEmail;
    }

    public String getWebhookUrl() {
        return webhookUrl;
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public String getBarkUrl() {
        return barkUrl;
    }

    public String getGotifyUrl() {
        return gotifyUrl;
    }

    public String getGotifyToken() {
        return gotifyToken;
    }

    public int getGotifyPriority() {
        return gotifyPriority;
    }

    public boolean isUpstreamModelUpdateNotifyEnabled() {
        return upstreamModelUpdateNotifyEnabled;
    }
}
