package com.tingyao.ai.newapi.web.dto.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** PUT /api/user/setting 的前端通知设置请求。 */
@Getter
@Setter
public class UserNotificationSettingsRequest {

    /** 前端选择的通知方式。 */
    @JsonProperty("notify_type")
    private String notifyType;

    @JsonProperty("quota_warning_threshold")
    private BigDecimal quotaWarningThreshold;

    /** 与所选通道对应的目标和凭据字段。 */
    @JsonProperty("notification_email")
    private String notificationEmail;

    @JsonProperty("webhook_url")
    private String webhookUrl;

    @JsonProperty("webhook_secret")
    private String webhookSecret;

    @JsonProperty("bark_url")
    private String barkUrl;

    @JsonProperty("gotify_url")
    private String gotifyUrl;

    @JsonProperty("gotify_token")
    private String gotifyToken;

    @JsonProperty("gotify_priority")
    private int gotifyPriority;

    @JsonProperty("upstream_model_update_notify_enabled")
    private Boolean upstreamModelUpdateNotifyEnabled;

    @JsonProperty("accept_unset_model_ratio_model")
    private boolean acceptUnsetModelRatioModel;

    @JsonProperty("record_ip_log")
    private boolean recordIpLog;
}
