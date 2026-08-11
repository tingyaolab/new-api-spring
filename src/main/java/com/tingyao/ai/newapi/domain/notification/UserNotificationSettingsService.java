package com.tingyao.ai.newapi.domain.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettingsUpdateCommand;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 按 Go 用户设置接口语义校验并重建通知 Setting JSON。 */
@Service
public class UserNotificationSettingsService {

    private final UserRepository userRepository;
    private final NotificationSettingsParser notificationSettingsParser;
    private final ObjectMapper objectMapper;

    public UserNotificationSettingsService(UserRepository userRepository,
                                           NotificationSettingsParser notificationSettingsParser,
                                           ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.notificationSettingsParser = notificationSettingsParser;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void update(Integer userId, UserNotificationSettingsUpdateCommand command) {
        validateCommand(command);
        // 权限判断必须基于数据库角色，不能信任前端传入的管理员开关。
        UserEntity userEntity = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User was not found"));
        UserNotificationSettings existingSettings = notificationSettingsParser.parse(userEntity.getSetting());
        boolean upstreamModelUpdateEnabled = resolveUpstreamModelUpdateEnabled(userEntity, existingSettings, command);
        userRepository.updateSetting(userId, writeSetting(command, upstreamModelUpdateEnabled));
    }

    private void validateCommand(UserNotificationSettingsUpdateCommand command) {
        if (command == null || !NotificationMethod.isSupported(command.getNotifyType())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Notification type is invalid");
        }
        BigDecimal threshold = command.getQuotaWarningThreshold();
        if (threshold == null || threshold.signum() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota warning threshold must be positive");
        }
        NotificationMethod notificationMethod = NotificationMethod.resolve(command.getNotifyType());
        switch (notificationMethod) {
            case EMAIL -> validateEmail(command.getNotificationEmail());
            case WEBHOOK -> validateWebhook(command.getWebhookUrl());
            case BARK -> validateHttpUrl(command.getBarkUrl(), "Bark URL is required");
            case GOTIFY -> validateGotify(command);
        }
    }

    private void validateEmail(String notificationEmail) {
        if (notificationEmail != null && !notificationEmail.isBlank() && !notificationEmail.contains("@")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Notification email is invalid");
        }
    }

    private void validateWebhook(String webhookUrl) {
        if (webhookUrl == null || webhookUrl.isBlank() || !isUriValid(webhookUrl)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Webhook URL is invalid");
        }
    }

    private void validateHttpUrl(String rawUrl, String emptyMessage) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, emptyMessage);
        }
        if ((!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) || !isUriValid(rawUrl)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Notification URL is invalid");
        }
    }

    private void validateGotify(UserNotificationSettingsUpdateCommand command) {
        validateHttpUrl(command.getGotifyUrl(), "Gotify URL is required");
        if (command.getGotifyToken() == null || command.getGotifyToken().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gotify token is required");
        }
    }

    private boolean isUriValid(String rawUrl) {
        try {
            new URI(rawUrl);
            return true;
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean resolveUpstreamModelUpdateEnabled(UserEntity userEntity,
                                                       UserNotificationSettings existingSettings,
                                                       UserNotificationSettingsUpdateCommand command) {
        // 与 Go 一致：非管理员提交时保留数据库中已有的开关状态。
        if (userEntity.getRole() != null
                && userEntity.getRole() >= AuthConstants.ROLE_ADMIN_USER
                && command.getUpstreamModelUpdateNotifyEnabled() != null) {
            return command.getUpstreamModelUpdateNotifyEnabled();
        }
        return existingSettings.isUpstreamModelUpdateNotifyEnabled();
    }

    private String writeSetting(UserNotificationSettingsUpdateCommand command,
                                boolean upstreamModelUpdateEnabled) {
        // Go 的该接口整体重建 Setting，不能沿用订阅偏好的保留字段写法。
        ObjectNode settingNode = objectMapper.createObjectNode();
        settingNode.put("notify_type", command.getNotifyType());
        settingNode.put("quota_warning_threshold", command.getQuotaWarningThreshold());
        settingNode.put("gotify_priority", normalizeGotifyPriority(command.getGotifyPriority()));
        if (upstreamModelUpdateEnabled) {
            settingNode.put("upstream_model_update_notify_enabled", true);
        }
        if (command.isAcceptUnsetModelRatioModel()) {
            settingNode.put("accept_unset_model_ratio_model", true);
        }
        if (command.isRecordIpLog()) {
            settingNode.put("record_ip_log", true);
        }
        writeChannelSetting(settingNode, command);
        try {
            return objectMapper.writeValueAsString(settingNode);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize user setting");
        }
    }

    private void writeChannelSetting(ObjectNode settingNode, UserNotificationSettingsUpdateCommand command) {
        // 只写当前选择通道所需字段，避免遗留已切换通道的凭据。
        NotificationMethod notificationMethod = NotificationMethod.resolve(command.getNotifyType());
        switch (notificationMethod) {
            case EMAIL -> writeOptionalText(settingNode, "notification_email", command.getNotificationEmail());
            case WEBHOOK -> {
                settingNode.put("webhook_url", command.getWebhookUrl());
                writeOptionalText(settingNode, "webhook_secret", command.getWebhookSecret());
            }
            case BARK -> settingNode.put("bark_url", command.getBarkUrl());
            case GOTIFY -> {
                settingNode.put("gotify_url", command.getGotifyUrl());
                settingNode.put("gotify_token", command.getGotifyToken());
            }
        }
    }

    private void writeOptionalText(ObjectNode settingNode, String fieldName, String value) {
        if (value != null && !value.isBlank()) {
            settingNode.put(fieldName, value);
        }
    }

    private int normalizeGotifyPriority(int priority) {
        return priority < 0 || priority > 10 ? 5 : priority;
    }
}
