package com.tingyao.ai.newapi.domain.channel.vertex;

public class VertexAiServiceAccountToken {

    private final VertexAiCredentials credentials;
    private final String accessToken;

    public VertexAiServiceAccountToken(VertexAiCredentials credentials, String accessToken) {
        this.credentials = credentials;
        this.accessToken = accessToken;
    }

    public VertexAiCredentials getCredentials() {
        return credentials;
    }

    public String getAccessToken() {
        return accessToken;
    }
}
