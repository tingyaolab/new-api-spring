package com.tingyao.ai.newapi.common.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 携带 i18n 消息 key 和 Go 风格命名参数的业务异常。 */
public class I18nBusinessException extends BusinessException {

    private final String messageKey;
    private final Map<String, Object> templateData;

    public I18nBusinessException(ErrorCode errorCode, String messageKey) {
        this(errorCode, messageKey, Collections.emptyMap());
    }

    /** 无 i18n 服务的兼容入口使用英文回退文案。 */
    public I18nBusinessException(ErrorCode errorCode,
                                 String messageKey,
                                 String fallbackMessage) {
        super(errorCode, fallbackMessage);
        this.messageKey = messageKey;
        this.templateData = Collections.emptyMap();
    }

    public I18nBusinessException(ErrorCode errorCode,
                                 String messageKey,
                                 Map<String, ?> templateData) {
        super(errorCode, messageKey);
        this.messageKey = messageKey;
        this.templateData = copyTemplateData(templateData);
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Map<String, Object> getTemplateData() {
        return templateData;
    }

    private Map<String, Object> copyTemplateData(Map<String, ?> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> copiedData = new LinkedHashMap<>();
        copiedData.putAll(source);
        return Collections.unmodifiableMap(copiedData);
    }
}
