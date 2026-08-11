package com.tingyao.ai.newapi.domain.channel.ollama.model;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;

/** Ollama 渠道操作结果。 */
@Getter
public class OllamaChannelResult {

    /** 是否操作成功 */
    private final boolean success;

    /** 失败对应的 HTTP 错误码 */
    private final ErrorCode errorCode;

    /** 国际化消息键 */
    private final String messageKey;

    /** 国际化模板参数 */
    private final Map<String, Object> templateData;

    /** Ollama 服务版本 */
    private final String version;

    private OllamaChannelResult(boolean success, ErrorCode errorCode, String messageKey,
                                Map<String, ?> templateData, String version) {
        this.success = success;
        this.errorCode = errorCode;
        this.messageKey = messageKey;
        Map<String, Object> copiedData = new LinkedHashMap<>();
        if (templateData != null) {
            copiedData.putAll(templateData);
        }
        this.templateData = Collections.unmodifiableMap(copiedData);
        this.version = version;
    }

    public static OllamaChannelResult success(String messageKey, Map<String, ?> templateData) {
        return new OllamaChannelResult(true, null, messageKey, templateData, null);
    }

    public static OllamaChannelResult versionSuccess(String version) {
        return new OllamaChannelResult(true, null, null, null, version);
    }

    public static OllamaChannelResult failure(ErrorCode errorCode, String messageKey) {
        return new OllamaChannelResult(false, errorCode, messageKey, null, null);
    }
}
