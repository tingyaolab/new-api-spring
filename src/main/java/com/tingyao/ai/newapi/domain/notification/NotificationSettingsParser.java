package com.tingyao.ai.newapi.domain.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import org.springframework.stereotype.Service;

/** 统一解析用户 Setting 中与通知有关的字段。 */
@Service
public class NotificationSettingsParser {

    private final ObjectMapper objectMapper;

    public NotificationSettingsParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 非法 JSON 按 Go 的零值设置处理，通知链路不能因此中断。 */
    public UserNotificationSettings parse(String setting) {
        JsonNode settingNode = readSettingNode(setting);
        return new UserNotificationSettings(
                NotificationMethod.resolve(readText(settingNode, "notify_type")),
                readInt(settingNode, "quota_warning_threshold"),
                readText(settingNode, "notification_email"),
                readText(settingNode, "webhook_url"),
                readText(settingNode, "webhook_secret"),
                readText(settingNode, "bark_url"),
                readText(settingNode, "gotify_url"),
                readText(settingNode, "gotify_token"),
                readInt(settingNode, "gotify_priority"),
                readBoolean(settingNode, "upstream_model_update_notify_enabled")
        );
    }

    private JsonNode readSettingNode(String setting) {
        if (setting == null || setting.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(setting);
        } catch (Exception exception) {
            // 历史 Setting 可能被手工修改，读取失败时回退零值配置。
            return null;
        }
    }

    private String readText(JsonNode settingNode, String fieldName) {
        JsonNode fieldNode = settingNode == null ? null : settingNode.get(fieldName);
        return fieldNode == null || fieldNode.isNull() ? "" : fieldNode.asText("");
    }

    private int readInt(JsonNode settingNode, String fieldName) {
        JsonNode fieldNode = settingNode == null ? null : settingNode.get(fieldName);
        return fieldNode == null || !fieldNode.isNumber() ? 0 : fieldNode.intValue();
    }

    private boolean readBoolean(JsonNode settingNode, String fieldName) {
        JsonNode fieldNode = settingNode == null ? null : settingNode.get(fieldName);
        return fieldNode != null && fieldNode.asBoolean(false);
    }
}
