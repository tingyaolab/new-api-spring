package com.tingyao.ai.newapi.domain.channel.vertex;

public class VertexAiChannelSettings {

    private final String keyType;
    private final String region;

    public VertexAiChannelSettings(String keyType, String region) {
        this.keyType = keyType;
        this.region = region;
    }

    public String getKeyType() {
        return keyType;
    }

    public String getRegion() {
        return region;
    }

    public boolean isApiKeyMode() {
        return VertexAiConstants.KEY_TYPE_API_KEY.equals(keyType);
    }
}
