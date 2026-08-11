package com.tingyao.ai.newapi.domain.task.model;

import java.util.LinkedHashMap;
import java.util.Map;

public class TaskSubmitRequest {

    private String requestPath;
    private String relayMode;
    private String action;
    private String platform;
    private String originTaskId;
    private boolean openAiVideoApi;
    private byte[] bodyBytes;
    private Map<String, String> headers = new LinkedHashMap<>();

    public String getRequestPath() {
        return requestPath;
    }

    public void setRequestPath(String requestPath) {
        this.requestPath = requestPath;
    }

    public String getRelayMode() {
        return relayMode;
    }

    public void setRelayMode(String relayMode) {
        this.relayMode = relayMode;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getOriginTaskId() {
        return originTaskId;
    }

    public void setOriginTaskId(String originTaskId) {
        this.originTaskId = originTaskId;
    }

    public boolean isOpenAiVideoApi() {
        return openAiVideoApi;
    }

    public void setOpenAiVideoApi(boolean openAiVideoApi) {
        this.openAiVideoApi = openAiVideoApi;
    }

    public byte[] getBodyBytes() {
        return bodyBytes;
    }

    public void setBodyBytes(byte[] bodyBytes) {
        this.bodyBytes = bodyBytes;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(headers);
    }
}
