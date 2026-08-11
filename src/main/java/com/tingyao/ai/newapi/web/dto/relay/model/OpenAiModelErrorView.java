package com.tingyao.ai.newapi.web.dto.relay.model;

/** OpenAI 单模型错误响应。 */
public class OpenAiModelErrorView {

    /** 错误详情 */
    private final OpenAiModelErrorDetailView error;

    public OpenAiModelErrorView(OpenAiModelErrorDetailView error) {
        this.error = error;
    }

    public OpenAiModelErrorDetailView getError() { return error; }
}
