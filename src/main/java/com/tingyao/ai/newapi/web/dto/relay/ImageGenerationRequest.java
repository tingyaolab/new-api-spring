package com.tingyao.ai.newapi.web.dto.relay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** OpenAI images/generations 兼容请求。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ImageGenerationRequest {

    private String model;
    private String prompt;
    private Integer n;
    private String size;
    private String quality;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    public Integer getN() {
        return n;
    }

    public void setN(Integer n) {
        this.n = n;
    }

    public String getSize() {
        return size;
    }

    public void setSize(String size) {
        this.size = size;
    }

    public String getQuality() {
        return quality;
    }

    public void setQuality(String quality) {
        this.quality = quality;
    }
}
