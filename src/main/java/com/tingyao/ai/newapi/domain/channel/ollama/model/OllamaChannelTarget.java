package com.tingyao.ai.newapi.domain.channel.ollama.model;

import lombok.Getter;

/** 已校验的 Ollama 上游访问目标。 */
@Getter
public class OllamaChannelTarget {

    /** 渠道 ID */
    private final Integer channelId;

    /** 上游基础地址 */
    private final String baseUrl;

    /** 首个渠道密钥 */
    private final String apiKey;

    public OllamaChannelTarget(Integer channelId, String baseUrl, String apiKey) {
        this.channelId = channelId;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
    }
}
