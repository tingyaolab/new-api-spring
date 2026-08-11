package com.tingyao.ai.newapi.domain.notification.delivery;

import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import org.springframework.stereotype.Component;

/** 将 Go 通知正文中的 {{value}} 参数按顺序替换为实际值。 */
@Component
public class NotificationContentRenderer {

    private static final String VALUE_PLACEHOLDER = "{{value}}";

    /** 仅替换每个值对应的第一个占位符，保留未提供值的模板文本。 */
    public String render(UserNotificationMessage message) {
        String content = message.getContent() == null ? "" : message.getContent();
        for (Object value : message.getValues()) {
            int placeholderIndex = content.indexOf(VALUE_PLACEHOLDER);
            if (placeholderIndex < 0) {
                break;
            }
            String renderedValue = value == null ? "<nil>" : String.valueOf(value);
            content = content.substring(0, placeholderIndex)
                    + renderedValue
                    + content.substring(placeholderIndex + VALUE_PLACEHOLDER.length());
        }
        return content;
    }
}
