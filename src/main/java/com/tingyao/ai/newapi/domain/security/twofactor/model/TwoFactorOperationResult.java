package com.tingyao.ai.newapi.domain.security.twofactor.model;

import java.util.Collections;
import java.util.Map;

/** 承载 2FA 业务结果和待翻译消息 key。 */
public class TwoFactorOperationResult<T> {

    private final boolean success;
    private final String messageKey;
    private final Map<String, Object> templateData;
    private final T data;

    private TwoFactorOperationResult(boolean success,
                                     String messageKey,
                                     Map<String, Object> templateData,
                                     T data) {
        this.success = success;
        this.messageKey = messageKey;
        this.templateData = templateData;
        this.data = data;
    }

    public static <T> TwoFactorOperationResult<T> success(String messageKey, T data) {
        return new TwoFactorOperationResult<>(true, messageKey, Collections.emptyMap(), data);
    }

    public static <T> TwoFactorOperationResult<T> failure(String messageKey) {
        return new TwoFactorOperationResult<>(false, messageKey, Collections.emptyMap(), null);
    }

    public static <T> TwoFactorOperationResult<T> failure(String messageKey, Map<String, Object> templateData) {
        return new TwoFactorOperationResult<>(false, messageKey, Map.copyOf(templateData), null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Map<String, Object> getTemplateData() {
        return templateData;
    }

    public T getData() {
        return data;
    }
}
