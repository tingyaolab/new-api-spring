package com.tingyao.ai.newapi.web.dto.relay.embedding;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

/** OpenAI Embeddings 协议请求。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmbeddingRequest {

    /** 请求模型；Go 解析阶段允许为空。 */
    private String model;
    /** 嵌入内容，支持字符串或数组。 */
    private JsonNode input;
    /** 向量编码格式。 */
    private String encodingFormat;
    /** 期望的输出维度。 */
    private Integer dimensions;
    /** 调用方标识。 */
    private String user;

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

    public String getEncodingFormat() {
        return encodingFormat;
    }

    public void setEncodingFormat(String encodingFormat) {
        this.encodingFormat = encodingFormat;
    }

    public Integer getDimensions() {
        return dimensions;
    }

    public void setDimensions(Integer dimensions) {
        this.dimensions = dimensions;
    }

    public String getUser() {
        return user;
    }

    public void setUser(String user) {
        this.user = user;
    }
}
