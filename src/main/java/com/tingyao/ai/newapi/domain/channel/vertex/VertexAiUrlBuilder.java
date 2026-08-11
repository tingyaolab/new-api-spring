package com.tingyao.ai.newapi.domain.channel.vertex;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;
@Service
public class VertexAiUrlBuilder {

    private static final String DEFAULT_API_VERSION = "v1";
    private static final String OPEN_SOURCE_API_VERSION = "v1beta1";
    private static final String GOOGLE_PUBLISHER = "google";
    private static final String ANTHROPIC_PUBLISHER = "anthropic";

    private final VertexAiSettingsResolver vertexAiSettingsResolver;

    public VertexAiUrlBuilder(VertexAiSettingsResolver vertexAiSettingsResolver) {
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
    }

    public String buildGeminiGenerateContentUrl(ChannelEntity channelEntity,
                                                String modelName,
                                                boolean stream,
                                                String apiKey) {
        VertexAiRequestMode requestMode = vertexAiSettingsResolver.resolveRequestMode(modelName);
        if (requestMode != VertexAiRequestMode.GEMINI) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI non-Gemini mode is not implemented yet");
        }

        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        if (!channelSettings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex AI API key is not configured");
        }

        String upstreamUrl = buildGeminiGenerateContentUrl(channelEntity, modelName, stream, "", channelSettings.getRegion());
        String querySeparator = stream ? "&" : "?";
        return upstreamUrl + querySeparator + "key=" + UriUtils.encodeQueryParam(apiKey, StandardCharsets.UTF_8);
    }

    public String buildGeminiGenerateContentUrlWithServiceAccount(ChannelEntity channelEntity,
                                                                  String modelName,
                                                                  boolean stream,
                                                                  String projectId) {
        VertexAiRequestMode requestMode = vertexAiSettingsResolver.resolveRequestMode(modelName);
        if (requestMode != VertexAiRequestMode.GEMINI) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI non-Gemini mode is not implemented yet");
        }
        if (projectId == null || projectId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }

        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        return buildGeminiGenerateContentUrl(channelEntity, modelName, stream, projectId, channelSettings.getRegion());
    }

    public String buildClaudeRawPredictUrl(ChannelEntity channelEntity,
                                           String modelName,
                                           boolean stream,
                                           String apiKey) {
        ensureRequestMode(modelName, VertexAiRequestMode.CLAUDE);
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        if (!channelSettings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex AI API key is not configured");
        }

        String upstreamUrl = buildClaudeRawPredictUrl(channelEntity, modelName, stream, "", channelSettings.getRegion());
        return appendApiKey(upstreamUrl, apiKey);
    }

    public String buildClaudeRawPredictUrlWithServiceAccount(ChannelEntity channelEntity,
                                                             String modelName,
                                                             boolean stream,
                                                             String projectId) {
        ensureRequestMode(modelName, VertexAiRequestMode.CLAUDE);
        if (projectId == null || projectId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }

        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        return buildClaudeRawPredictUrl(channelEntity, modelName, stream, projectId, channelSettings.getRegion());
    }

    public String buildOpenSourceChatCompletionsUrlWithServiceAccount(ChannelEntity channelEntity,
                                                                      String modelName,
                                                                      String projectId) {
        ensureRequestMode(modelName, VertexAiRequestMode.OPEN_SOURCE);
        if (projectId == null || projectId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }

        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        if (channelSettings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI OpenSource mode does not support API key authentication");
        }
        String baseUrl = buildApiBaseUrl(channelEntity.getBaseUrl(), OPEN_SOURCE_API_VERSION, projectId, channelSettings.getRegion());
        return baseUrl + "/endpoints/openapi/chat/completions";
    }

    /** Imagen 使用 Vertex predict，同一渠道同时支持 API Key 与服务账号。 */
    public String buildImagenPredictUrl(ChannelEntity channelEntity, String modelName, String apiKey) {
        ensureRequestMode(modelName, VertexAiRequestMode.GEMINI);
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        if (!channelSettings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex AI API key is not configured");
        }
        return appendApiKey(buildImagenPredictUrl(channelEntity, modelName, "", channelSettings.getRegion()), apiKey);
    }

    public String buildImagenPredictUrlWithServiceAccount(ChannelEntity channelEntity,
                                                          String modelName,
                                                          String projectId) {
        ensureRequestMode(modelName, VertexAiRequestMode.GEMINI);
        if (projectId == null || projectId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account project id is required");
        }
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(channelEntity, modelName);
        return buildImagenPredictUrl(channelEntity, modelName, projectId, channelSettings.getRegion());
    }

    private String buildGeminiGenerateContentUrl(ChannelEntity channelEntity,
                                                 String modelName,
                                                 boolean stream,
                                                 String projectId,
                                                 String region) {
        String action = stream ? "streamGenerateContent?alt=sse" : "generateContent";
        String baseUrl = buildApiBaseUrl(channelEntity.getBaseUrl(), DEFAULT_API_VERSION, projectId, region);
        return baseUrl + "/publishers/" + GOOGLE_PUBLISHER + "/models/" + modelName + ":" + action;
    }

    private String buildClaudeRawPredictUrl(ChannelEntity channelEntity,
                                            String modelName,
                                            boolean stream,
                                            String projectId,
                                            String region) {
        String action = stream ? "streamRawPredict?alt=sse" : "rawPredict";
        String baseUrl = buildApiBaseUrl(channelEntity.getBaseUrl(), DEFAULT_API_VERSION, projectId, region);
        return baseUrl + "/publishers/" + ANTHROPIC_PUBLISHER
                + "/models/" + mapClaudeModelName(modelName) + ":" + action;
    }

    private String buildImagenPredictUrl(ChannelEntity channelEntity,
                                         String modelName,
                                         String projectId,
                                         String region) {
        String baseUrl = buildApiBaseUrl(channelEntity.getBaseUrl(), DEFAULT_API_VERSION, projectId, region);
        return baseUrl + "/publishers/" + GOOGLE_PUBLISHER + "/models/" + modelName + ":predict";
    }

    private void ensureRequestMode(String modelName, VertexAiRequestMode expectedRequestMode) {
        VertexAiRequestMode requestMode = vertexAiSettingsResolver.resolveRequestMode(modelName);
        if (requestMode != expectedRequestMode) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI request mode does not match model");
        }
    }

    private String appendApiKey(String upstreamUrl, String apiKey) {
        String querySeparator = upstreamUrl.contains("?") ? "&" : "?";
        return upstreamUrl + querySeparator + "key=" + UriUtils.encodeQueryParam(apiKey, StandardCharsets.UTF_8);
    }

    private String mapClaudeModelName(String modelName) {
        String normalizedModelName = modelName == null ? "" : modelName.trim();
        return switch (normalizedModelName) {
            case "claude-3-sonnet-20240229" -> "claude-3-sonnet@20240229";
            case "claude-3-opus-20240229" -> "claude-3-opus@20240229";
            case "claude-3-haiku-20240307" -> "claude-3-haiku@20240307";
            case "claude-3-5-sonnet-20240620" -> "claude-3-5-sonnet@20240620";
            case "claude-3-5-sonnet-20241022" -> "claude-3-5-sonnet-v2@20241022";
            case "claude-3-7-sonnet-20250219" -> "claude-3-7-sonnet@20250219";
            case "claude-sonnet-4-20250514" -> "claude-sonnet-4@20250514";
            case "claude-opus-4-20250514" -> "claude-opus-4@20250514";
            case "claude-opus-4-1-20250805" -> "claude-opus-4-1@20250805";
            case "claude-sonnet-4-5-20250929" -> "claude-sonnet-4-5@20250929";
            case "claude-haiku-4-5-20251001" -> "claude-haiku-4-5@20251001";
            case "claude-opus-4-5-20251101" -> "claude-opus-4-5@20251101";
            case "claude-opus-4-6" -> "claude-opus-4-6";
            case "claude-opus-4-7" -> "claude-opus-4-7";
            case "claude-opus-4-8" -> "claude-opus-4-8";
            default -> normalizedModelName;
        };
    }

    private String buildApiBaseUrl(String baseUrl, String version, String projectId, String region) {
        String normalizedRegion = normalizeRegion(region);
        String normalizedBaseUrl = normalizeBaseUrl(baseUrl);
        if (!normalizedBaseUrl.isEmpty()) {
            String versionedBaseUrl = appendApiVersion(normalizedBaseUrl, version);
            if (projectId == null || projectId.isBlank()) {
                return versionedBaseUrl;
            }
            return versionedBaseUrl + "/projects/" + projectId.trim() + "/locations/" + normalizedRegion;
        }

        if ("global".equals(normalizedRegion)) {
            if (projectId == null || projectId.isBlank()) {
                return "https://aiplatform.googleapis.com/" + version;
            }
            return "https://aiplatform.googleapis.com/" + version
                    + "/projects/" + projectId.trim() + "/locations/global";
        }
        String regionalBaseUrl = "https://" + normalizedRegion + "-aiplatform.googleapis.com/" + version;
        if (projectId == null || projectId.isBlank()) {
            return regionalBaseUrl;
        }
        return regionalBaseUrl + "/projects/" + projectId.trim() + "/locations/" + normalizedRegion;
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "";
        }
        String normalizedBaseUrl = baseUrl.trim();
        while (normalizedBaseUrl.endsWith("/")) {
            normalizedBaseUrl = normalizedBaseUrl.substring(0, normalizedBaseUrl.length() - 1);
        }
        return normalizedBaseUrl;
    }

    private String appendApiVersion(String baseUrl, String version) {
        String normalizedVersion = version == null ? "" : version.trim();
        if (normalizedVersion.isEmpty() || baseUrl.endsWith("/" + normalizedVersion)) {
            return baseUrl;
        }
        return baseUrl + "/" + normalizedVersion;
    }

    private String normalizeRegion(String region) {
        if (region == null || region.isBlank()) {
            return "global";
        }
        return region.trim();
    }
}
