package com.tingyao.ai.newapi.domain.channel.ollama;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelTarget;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 使用 SSRF 防护客户端执行 Ollama 模型管理请求。 */
@Component
public class OllamaChannelRemoteClient {

    private static final Duration PULL_TIMEOUT = Duration.ofMinutes(30);
    private static final Duration STREAM_PULL_TIMEOUT = Duration.ofHours(1);
    private static final Duration DELETE_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration VERSION_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_VERSION_RESPONSE_BYTES = 1024 * 1024;

    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final ObjectMapper objectMapper;

    public OllamaChannelRemoteClient(SsrfProtectedRemoteContentClient remoteContentClient,
                                     ObjectMapper objectMapper) {
        this.remoteContentClient = remoteContentClient;
        this.objectMapper = objectMapper;
    }

    /** 同步拉取由 Ollama 完整执行后才返回。 */
    public void pullModel(OllamaChannelTarget target, String modelName) throws IOException {
        try (RemoteContentResponse response = remoteContentClient.post(buildUrl(target.getBaseUrl(), "/api/pull"),
                authorization(target.getApiKey()), pullRequest(modelName, false), null, PULL_TIMEOUT)) {
            requireOk(response, "Ollama pull");
        }
    }

    /** 返回仍由调用方关闭的流式响应，以避免大模型拉取进度聚合到内存。 */
    public RemoteContentResponse openPullStream(OllamaChannelTarget target, String modelName) throws IOException {
        RemoteContentResponse response = remoteContentClient.post(buildUrl(target.getBaseUrl(), "/api/pull"),
                authorization(target.getApiKey()), pullRequest(modelName, true), null, STREAM_PULL_TIMEOUT);
        try {
            requireOk(response, "Ollama pull stream");
            return response;
        } catch (IOException exception) {
            response.close();
            throw exception;
        }
    }

    public void deleteModel(OllamaChannelTarget target, String modelName) throws IOException {
        try (RemoteContentResponse response = remoteContentClient.delete(buildUrl(target.getBaseUrl(), "/api/delete"),
                Map.of("Authorization", authorizationValue(target.getApiKey()), "Content-Type", "application/json"),
                deleteRequest(modelName), DELETE_TIMEOUT)) {
            requireOk(response, "Ollama delete");
        }
    }

    public String fetchVersion(OllamaChannelTarget target) throws IOException {
        try (RemoteContentResponse response = remoteContentClient.get(buildUrl(target.getBaseUrl(), "/api/version"),
                authorization(target.getApiKey()), VERSION_TIMEOUT)) {
            requireOk(response, "Ollama version");
            byte[] body = response.getBody().readNBytes(MAX_VERSION_RESPONSE_BYTES + 1);
            if (body.length > MAX_VERSION_RESPONSE_BYTES) {
                throw new IOException("Ollama version response exceeds size limit");
            }
            JsonNode responseBody = objectMapper.readTree(body);
            String version = responseBody.path("version").asText();
            if (version.isBlank()) {
                throw new IOException("Ollama version response has no version");
            }
            return version;
        }
    }

    private byte[] pullRequest(String modelName, boolean stream) throws IOException {
        return objectMapper.writeValueAsBytes(Map.of("name", modelName, "stream", stream));
    }

    private byte[] deleteRequest(String modelName) throws IOException {
        return objectMapper.writeValueAsBytes(Map.of("name", modelName));
    }

    private Map<String, String> authorization(String apiKey) {
        return Map.of("Authorization", authorizationValue(apiKey), "Content-Type", "application/json");
    }

    private String authorizationValue(String apiKey) {
        return apiKey == null || apiKey.isBlank() ? "" : "Bearer " + apiKey;
    }

    private void requireOk(RemoteContentResponse response, String operation) throws IOException {
        if (response.getStatusCode() != 200) {
            throw new IOException(operation + " upstream returned HTTP " + response.getStatusCode());
        }
    }

    private String buildUrl(String baseUrl, String path) {
        return baseUrl.replaceFirst("/+$", "") + path;
    }
}
