package com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config;

/** Qwen-TTS-Realtime WebSocket 的已解析调用配置。 */
public class QwenRealtimeTtsChannelConfig {

    private final String endpoint;
    private final String apiKey;
    private final String workspaceId;
    private final String voice;

    public QwenRealtimeTtsChannelConfig(String endpoint, String apiKey, String workspaceId, String voice) {
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.workspaceId = workspaceId;
        this.voice = voice;
    }

    public String getEndpoint() { return endpoint; }
    public String getApiKey() { return apiKey; }
    public String getWorkspaceId() { return workspaceId; }
    public String getVoice() { return voice; }
}
