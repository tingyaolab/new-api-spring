package com.tingyao.ai.newapi.domain.channel.test.model;

/** Go 内置渠道测试端点类型。 */
public enum ChannelTestEndpoint {

    OPENAI("openai", "/v1/chat/completions"),
    OPENAI_RESPONSE("openai-response", "/v1/responses"),
    OPENAI_RESPONSE_COMPACT("openai-response-compact", "/v1/responses/compact"),
    ANTHROPIC("anthropic", "/v1/messages"),
    GEMINI("gemini", "/v1beta/models/{model}:generateContent"),
    JINA_RERANK("jina-rerank", "/v1/rerank"),
    IMAGE_GENERATION("image-generation", "/v1/images/generations"),
    EMBEDDINGS("embeddings", "/v1/embeddings");

    /** 前端 endpoint_type 值。 */
    private final String value;
    /** Go 默认入口路径。 */
    private final String path;

    ChannelTestEndpoint(String value, String path) {
        this.value = value;
        this.path = path;
    }

    public String getValue() {
        return value;
    }

    public String getPath() {
        return path;
    }

    /** Go 对未知 endpoint_type 保持通用聊天请求回退。 */
    public static ChannelTestEndpoint fromValue(String value) {
        if (value != null) {
            for (ChannelTestEndpoint endpoint : values()) {
                if (endpoint.value.equals(value.trim())) {
                    return endpoint;
                }
            }
        }
        return OPENAI;
    }
}
