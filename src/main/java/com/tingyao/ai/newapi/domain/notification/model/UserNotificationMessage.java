package com.tingyao.ai.newapi.domain.notification.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 统一用户通知入口使用的无敏感信息消息。 */
public class UserNotificationMessage {

    /** 接收用户。 */
    private final Integer userId;

    /** 通知分类。 */
    private final String notificationType;
    private final String title;
    private final String content;

    /** 按 Go 模板顺序替换 {{value}} 的参数。 */
    private final List<Object> values;

    public UserNotificationMessage(Integer userId, String notificationType, String title, String content) {
        this(userId, notificationType, title, content, List.of());
    }

    public UserNotificationMessage(Integer userId,
                                   String notificationType,
                                   String title,
                                   String content,
                                   List<Object> values) {
        this.userId = userId;
        this.notificationType = notificationType;
        this.title = title;
        this.content = content;
        this.values = values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }

    public Integer getUserId() {
        return userId;
    }

    public String getNotificationType() {
        return notificationType;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public List<Object> getValues() {
        return values;
    }
}
