package com.tingyao.ai.newapi.domain.notification.model;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** 用户保存通知设置时的领域输入。 */
@Getter
@Setter
public class UserNotificationSettingsUpdateCommand {

    /** 通知发送方式。 */
    private String notifyType;

    /** 用户设置的预警阈值。 */
    private BigDecimal quotaWarningThreshold;

    /** 各通知通道的可选配置。 */
    private String notificationEmail;
    private String webhookUrl;
    private String webhookSecret;
    private String barkUrl;
    private String gotifyUrl;
    private String gotifyToken;
    private int gotifyPriority;

    /** 管理员模型更新提醒开关。 */
    private Boolean upstreamModelUpdateNotifyEnabled;
    private boolean acceptUnsetModelRatioModel;
    private boolean recordIpLog;
}
