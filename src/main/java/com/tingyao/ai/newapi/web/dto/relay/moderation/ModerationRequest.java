package com.tingyao.ai.newapi.web.dto.relay.moderation;

import com.fasterxml.jackson.databind.JsonNode;

/** OpenAI Moderations 请求字段。 */
public class ModerationRequest {

    /** 审核模型。 */
    private String model;

    /** 待审核输入。 */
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
