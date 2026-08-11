package com.tingyao.ai.newapi.web.dto.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;

/** OpenAI Responses Compact 请求字段。 */
public class ResponsesCompactionRequest {

    /** 模型名。 */
    private String model;

    /** 可选压缩输入。 */
    private JsonNode input;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public JsonNode getInput() {
        return input;
    }

    public void setInput(JsonNode input) {
        this.input = input;
    }
}
