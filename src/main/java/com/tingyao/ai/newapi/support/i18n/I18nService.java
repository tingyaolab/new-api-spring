package com.tingyao.ai.newapi.support.i18n;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Map;

/** 为业务代码提供 Go 风格消息 key 与命名参数翻译。 */
@Service
public class I18nService {

    private final MessageSource messageSource;
    private final UserLanguageResolver userLanguageResolver;

    public I18nService(MessageSource messageSource, UserLanguageResolver userLanguageResolver) {
        this.messageSource = messageSource;
        this.userLanguageResolver = userLanguageResolver;
    }

    public String translate(String messageKey) {
        return translate(messageKey, Collections.emptyMap());
    }

    /** 缺失翻译返回 key，命名参数格式保持 {{.Name}}。 */
    public String translate(String messageKey, Map<String, ?> templateData) {
        if (messageKey == null || messageKey.isBlank()) {
            return "";
        }
        String message = messageSource.getMessage(
                messageKey,
                null,
                messageKey,
                userLanguageResolver.resolveCurrentLocale()
        );
        return renderTemplate(message, templateData);
    }

    private String renderTemplate(String message, Map<String, ?> templateData) {
        if (templateData == null || templateData.isEmpty()) {
            return message;
        }
        String renderedMessage = message;
        for (Map.Entry<String, ?> entry : templateData.entrySet()) {
            String placeholder = "{{." + entry.getKey() + "}}";
            renderedMessage = renderedMessage.replace(placeholder, String.valueOf(entry.getValue()));
        }
        return renderedMessage;
    }
}
