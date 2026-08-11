package com.tingyao.ai.newapi.web.dto.relay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/** OpenAI 旧版 Completions 请求中参与校验和治理的字段。 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class RelayCompletionsRequest {

    /** 客户端请求模型。 */
    private String model;
    /** 文本、文本数组或 token ID 数组提示词。 */
    private JsonNode prompt;
    /** 是否使用 SSE 流式响应。 */
    private Boolean stream;
    /** 流式用量选项。 */
    private RelayStreamOptions streamOptions;
    /** 最大输出 token 数。 */
    private Integer maxTokens;
    /** 兼容上游扩展的最大输出 token 数。 */
    private Integer maxCompletionTokens;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public JsonNode getPrompt() {
        return prompt;
    }

    public void setPrompt(JsonNode prompt) {
        this.prompt = prompt;
    }

    public Boolean getStream() {
        return stream;
    }

    public void setStream(Boolean stream) {
        this.stream = stream;
    }

    public RelayStreamOptions getStreamOptions() {
        return streamOptions;
    }

    public void setStreamOptions(RelayStreamOptions streamOptions) {
        this.streamOptions = streamOptions;
    }

    public Integer getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(Integer maxTokens) {
        this.maxTokens = maxTokens;
    }

    public Integer getMaxCompletionTokens() {
        return maxCompletionTokens;
    }

    public void setMaxCompletionTokens(Integer maxCompletionTokens) {
        this.maxCompletionTokens = maxCompletionTokens;
    }
}
