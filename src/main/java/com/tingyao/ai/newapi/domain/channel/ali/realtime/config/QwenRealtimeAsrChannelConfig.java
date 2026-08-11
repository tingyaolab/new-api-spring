package com.tingyao.ai.newapi.domain.channel.ali.realtime.config;

/** Qwen-ASR 实时 WebSocket 的已解析调用配置。 */
public class QwenRealtimeAsrChannelConfig {

    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final String language;

    public QwenRealtimeAsrChannelConfig(String endpoint, String apiKey, String model, String language) {
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.model = model;
        this.language = language;
    }

    public String getEndpoint() { return endpoint; }
    public String getApiKey() { return apiKey; }
    public String getModel() { return model; }
    public String getLanguage() { return language; }
}
