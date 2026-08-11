package com.tingyao.ai.newapi.web.dto.relay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class RelayChatCompletionRequest {

    private String model;
    private String group;
    private List<RelayChatMessage> messages;
    /** 旧版 Completions 的输入，仅供共享治理和计量上下文使用。 */
    private JsonNode prompt;
    private Boolean stream;
    private RelayStreamOptions streamOptions;
    private Integer maxTokens;
    private Integer maxCompletionTokens;
    /** OpenAI 工具定义，用于透传和输入计量。 */
    private JsonNode tools;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public List<RelayChatMessage> getMessages() {
        return messages;
    }

    public void setMessages(List<RelayChatMessage> messages) {
        this.messages = messages;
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

    public JsonNode getTools() {
        return tools;
    }

    public void setTools(JsonNode tools) {
        this.tools = tools;
    }
}
