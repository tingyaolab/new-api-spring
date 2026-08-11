package com.tingyao.ai.newapi.domain.channel.google.realtime.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Service;

/** 解析 Google 实时转写渠道配置并生成无敏感信息的调用快照。 */
@Service
public class GoogleStreamingAsrChannelConfigResolver {

    private static final String SETTINGS_FIELD = "google_streaming_stt";
    private static final String DEFAULT_LOCATION = "global";
    private static final String DEFAULT_ENDPOINT = "speech.googleapis.com:443";
    private static final String DEFAULT_MODEL = "latest_long";
    private static final String DEFAULT_LANGUAGE_CODE = "en-US";
    private static final int DEFAULT_DEADLINE_SECONDS = 300;

    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final VertexAiAccessTokenService vertexAiAccessTokenService;

    public GoogleStreamingAsrChannelConfigResolver(ObjectMapper objectMapper,
                                                   ChannelKeyCodec channelKeyCodec,
                                                   VertexAiAccessTokenService vertexAiAccessTokenService) {
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
    }

    public GoogleStreamingAsrChannelConfig resolve(ChannelEntity channelEntity, int sampleRateHertz,
                                                   boolean interimResults) {
        validateChannel(channelEntity);
        validateAudioFormat(sampleRateHertz);
        rejectMultiKeyChannel(channelEntity);
        JsonNode settingsNode = readSettings(channelEntity.getSettings());
        GoogleStreamingAsrSettings settings = parseSettings(settingsNode);
        String credentialsJson = channelKeyCodec.decode(channelEntity);
        VertexAiServiceAccountToken serviceAccountToken = vertexAiAccessTokenService.getAccessToken(
                channelEntity.getId(), credentialsJson);
        String recognizer = resolveRecognizer(settings.getRecognizer(), serviceAccountToken.getCredentials().getProjectId(),
                settings.getLocation());
        GoogleGrpcCallConfig grpcCallConfig = new GoogleGrpcCallConfig(settings.getEndpoint(),
                serviceAccountToken.getAccessToken(), settings.getDeadlineSeconds(), true);
        GoogleStreamingAsrStartRequest startRequest = new GoogleStreamingAsrStartRequest(recognizer,
                settings.getModel(), settings.getLanguageCode(), sampleRateHertz, interimResults,
                settings.isVoiceActivityEventsEnabled(), settings.getSpeechBeginTimeoutMillis(),
                settings.getSpeechEndTimeoutMillis());
        return new GoogleStreamingAsrChannelConfig(grpcCallConfig, startRequest);
    }

    private void validateChannel(ChannelEntity channelEntity) {
        if (channelEntity == null || channelEntity.getId() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Google streaming STT channel is not available");
        }
    }

    private void validateAudioFormat(int sampleRateHertz) {
        if (sampleRateHertz <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT sample rate is invalid");
        }
    }

    private void rejectMultiKeyChannel(ChannelEntity channelEntity) {
        try {
            String channelInfo = channelEntity.getChannelInfo();
            if (channelInfo == null || channelInfo.isBlank()) {
                return;
            }
            JsonNode rootNode = objectMapper.readTree(channelInfo);
            if (!rootNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT channel info is invalid");
            }
            if (rootNode.path("is_multi_key").asBoolean(false)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                        "Google streaming STT does not support multi-key channels");
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT channel info is invalid");
        }
    }

    private JsonNode readSettings(String settingsJson) {
        if (settingsJson == null || settingsJson.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT settings are required");
        }
        try {
            JsonNode rootNode = objectMapper.readTree(settingsJson);
            JsonNode settingsNode = rootNode.get(SETTINGS_FIELD);
            if (settingsNode == null || !settingsNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT settings are required");
            }
            return settingsNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT settings are invalid");
        }
    }

    private GoogleStreamingAsrSettings parseSettings(JsonNode settingsNode) {
        if (!settingsNode.path("enabled").asBoolean(false)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT is not enabled for channel");
        }
        String location = readText(settingsNode, "location", DEFAULT_LOCATION);
        String endpoint = readText(settingsNode, "endpoint", DEFAULT_ENDPOINT);
        String recognizer = readText(settingsNode, "recognizer", "");
        String model = readText(settingsNode, "model", DEFAULT_MODEL);
        String languageCode = readText(settingsNode, "language_code", DEFAULT_LANGUAGE_CODE);
        int deadlineSeconds = readDeadlineSeconds(settingsNode);
        boolean voiceActivityEventsEnabled = settingsNode.path("voice_activity_events_enabled").asBoolean(true);
        Long speechBeginTimeoutMillis = readVoiceActivityTimeoutMillis(settingsNode, "speech_begin_timeout_ms");
        Long speechEndTimeoutMillis = readVoiceActivityTimeoutMillis(settingsNode, "speech_end_timeout_ms");
        validateVoiceActivitySettings(voiceActivityEventsEnabled, speechBeginTimeoutMillis, speechEndTimeoutMillis);
        validateEndpoint(endpoint);
        return new GoogleStreamingAsrSettings(location, endpoint, recognizer, model, languageCode, deadlineSeconds,
                voiceActivityEventsEnabled, speechBeginTimeoutMillis, speechEndTimeoutMillis);
    }

    private int readDeadlineSeconds(JsonNode settingsNode) {
        JsonNode deadlineNode = settingsNode.get("deadline_seconds");
        int deadlineSeconds = deadlineNode == null ? DEFAULT_DEADLINE_SECONDS : deadlineNode.asInt(-1);
        if (deadlineSeconds < 1 || deadlineSeconds > DEFAULT_DEADLINE_SECONDS) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT deadline is invalid");
        }
        return deadlineSeconds;
    }

    private Long readVoiceActivityTimeoutMillis(JsonNode settingsNode, String fieldName) {
        JsonNode timeoutNode = settingsNode.get(fieldName);
        if (timeoutNode == null || timeoutNode.isNull()) {
            return null;
        }
        if (!timeoutNode.canConvertToLong()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT voice activity timeout is invalid");
        }
        long timeoutMillis = timeoutNode.asLong();
        if (timeoutMillis <= 500 || timeoutMillis >= 60_000) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT voice activity timeout is invalid");
        }
        return timeoutMillis;
    }

    private void validateVoiceActivitySettings(boolean voiceActivityEventsEnabled, Long speechBeginTimeoutMillis,
                                               Long speechEndTimeoutMillis) {
        if (!voiceActivityEventsEnabled
                && (speechBeginTimeoutMillis != null || speechEndTimeoutMillis != null)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Google streaming STT voice activity timeout requires voice activity events");
        }
    }

    private String resolveRecognizer(String configuredRecognizer, String projectId, String location) {
        if (!configuredRecognizer.isBlank()) {
            return configuredRecognizer;
        }
        if (projectId == null || projectId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Google streaming STT service account project id is required");
        }
        return "projects/" + projectId.trim() + "/locations/" + location + "/recognizers/_";
    }

    private void validateEndpoint(String endpoint) {
        if (!endpoint.matches("^[A-Za-z0-9.-]+:[0-9]{1,5}$")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT endpoint is invalid");
        }
        int port = Integer.parseInt(endpoint.substring(endpoint.lastIndexOf(':') + 1));
        if (port < 1 || port > 65535) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming STT endpoint is invalid");
        }
    }

    private String readText(JsonNode settingsNode, String fieldName, String defaultValue) {
        JsonNode fieldNode = settingsNode.get(fieldName);
        if (fieldNode == null || fieldNode.asText().isBlank()) {
            return defaultValue;
        }
        return fieldNode.asText().trim();
    }

}
