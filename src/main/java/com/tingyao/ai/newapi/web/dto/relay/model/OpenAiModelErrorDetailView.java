package com.tingyao.ai.newapi.web.dto.relay.model;

/** OpenAI 单模型错误详情。 */
public class OpenAiModelErrorDetailView {

    /** 用户可见错误消息 */
    private final String message;

    /** OpenAI 错误类型 */
    private final String type;

    /** 错误参数名称 */
    private final String param;

    /** 稳定错误代码 */
    private final String code;

    public OpenAiModelErrorDetailView(String message, String type, String param, String code) {
        this.message = message;
        this.type = type;
        this.param = param;
        this.code = code;
    }

    public String getMessage() { return message; }

    public String getType() { return type; }

    public String getParam() { return param; }

    public String getCode() { return code; }
}
