package com.tingyao.ai.newapi.web.dto.relay;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class GeminiModelView {

    private final String name;
    private final Object baseModelId;
    private final Object version;
    private final String displayName;
    private final Object description;
    private final Object inputTokenLimit;
    private final Object outputTokenLimit;
    private final List<Object> supportedGenerationMethods;
    private final Object thinking;
    private final Object temperature;
    private final Object maxTemperature;
    private final Object topP;
    private final Object topK;

    public GeminiModelView(String name, String displayName) {
        this.name = name;
        this.baseModelId = null;
        this.version = null;
        this.displayName = displayName;
        this.description = null;
        this.inputTokenLimit = null;
        this.outputTokenLimit = null;
        this.supportedGenerationMethods = null;
        this.thinking = null;
        this.temperature = null;
        this.maxTemperature = null;
        this.topP = null;
        this.topK = null;
    }

    public String getName() {
        return name;
    }

    @JsonProperty("baseModelId")
    public Object getBaseModelId() {
        return baseModelId;
    }

    public Object getVersion() {
        return version;
    }

    @JsonProperty("displayName")
    public String getDisplayName() {
        return displayName;
    }

    public Object getDescription() {
        return description;
    }

    @JsonProperty("inputTokenLimit")
    public Object getInputTokenLimit() {
        return inputTokenLimit;
    }

    @JsonProperty("outputTokenLimit")
    public Object getOutputTokenLimit() {
        return outputTokenLimit;
    }

    @JsonProperty("supportedGenerationMethods")
    public List<Object> getSupportedGenerationMethods() {
        return supportedGenerationMethods;
    }

    public Object getThinking() {
        return thinking;
    }

    public Object getTemperature() {
        return temperature;
    }

    @JsonProperty("maxTemperature")
    public Object getMaxTemperature() {
        return maxTemperature;
    }

    @JsonProperty("topP")
    public Object getTopP() {
        return topP;
    }

    @JsonProperty("topK")
    public Object getTopK() {
        return topK;
    }
}
