package com.tingyao.ai.newapi.domain.systemsetting;

import java.util.Map;

/** 配置更新的业务结果，用于保留 Go 的 HTTP 200 失败响应语义。 */
public class OptionUpdateResult {

    private final boolean accepted;
    private final String message;
    private final String messageKey;
    private final Map<String, Object> parameters;

    private OptionUpdateResult(boolean accepted,
                               String message,
                               String messageKey,
                               Map<String, Object> parameters) {
        this.accepted = accepted;
        this.message = message;
        this.messageKey = messageKey;
        this.parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }

    public static OptionUpdateResult accepted() {
        return new OptionUpdateResult(true, "", null, Map.of());
    }

    public static OptionUpdateResult rejected(String message) {
        return new OptionUpdateResult(false, message, null, Map.of());
    }

    public static OptionUpdateResult rejectedKey(String messageKey) {
        return new OptionUpdateResult(false, "", messageKey, Map.of());
    }

    public static OptionUpdateResult rejectedKey(String messageKey, Map<String, Object> parameters) {
        return new OptionUpdateResult(false, "", messageKey, parameters);
    }

    public boolean isAccepted() {
        return accepted;
    }

    public String getMessage() {
        return message;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }
}
