package com.tingyao.ai.newapi.web.dto.relay.responses;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

/** OpenAI Responses 请求的最小字段模型。 */
public class ResponsesRequest {

    /** 请求模型。 */
    private String model;

    /** Responses 输入。 */
    private JsonNode input;

    /** 是否流式返回。 */
    private Boolean stream;

    /** 最大输出 token 数。 */
    @JsonProperty("max_output_tokens")
    private JsonNode maxOutputTokens;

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

    public Boolean getStream() {
        return stream;
    }

    public void setStream(Boolean stream) {
        this.stream = stream;
    }

    public JsonNode getMaxOutputTokens() {
        return maxOutputTokens;
    }

    public void setMaxOutputTokens(JsonNode maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }
}
