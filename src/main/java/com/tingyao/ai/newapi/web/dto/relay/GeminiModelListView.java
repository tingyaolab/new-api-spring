package com.tingyao.ai.newapi.web.dto.relay;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class GeminiModelListView {

    private final List<GeminiModelView> models;
    private final String nextPageToken;

    public GeminiModelListView(List<GeminiModelView> models, String nextPageToken) {
        this.models = models;
        this.nextPageToken = nextPageToken;
    }

    public List<GeminiModelView> getModels() {
        return models;
    }

    @JsonProperty("nextPageToken")
    public String getNextPageToken() {
        return nextPageToken;
    }
}
