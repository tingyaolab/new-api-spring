package com.tingyao.ai.newapi.web.dto.relay.model;

import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;

import java.util.List;

/** OpenAI 模型列表响应。 */
public class OpenAiModelListView {

    /** 列表对象类型 */
    private final String object;

    /** 请求是否成功 */
    private final boolean success;

    /** 可用模型列表 */
    private final List<OpenAiModelView> data;

    public OpenAiModelListView(String object, boolean success, List<OpenAiModelView> data) {
        this.object = object;
        this.success = success;
        this.data = data;
    }

    public String getObject() { return object; }

    public boolean isSuccess() { return success; }

    public List<OpenAiModelView> getData() { return data; }
}
