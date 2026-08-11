package com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Service;

/** 解析 Google 实时语音合成渠道配置并生成无敏感信息的调用快照。 */
@Service
public class GoogleStreamingTtsChannelConfigResolver {

    private static final String SETTINGS_FIELD = "google_streaming_tts";
    private static final String DEFAULT_ENDPOINT = "texttospeech.googleapis.com:443";
    private static final String DEFAULT_LANGUAGE_CODE = "en-US";
    private static final String DEFAULT_VOICE_NAME = "en-US-Chirp3-HD-Charon";
    private static final int DEFAULT_DEADLINE_SECONDS = 300;
    private static final int PCM_SAMPLE_RATE_HERTZ = 24_000;

    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final VertexAiAccessTokenService accessTokenService;

    public GoogleStreamingTtsChannelConfigResolver(ObjectMapper objectMapper, ChannelKeyCodec channelKeyCodec,
                                                   VertexAiAccessTokenService accessTokenService) {
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.accessTokenService = accessTokenService;
    }

    public GoogleStreamingTtsChannelConfig resolve(ChannelEntity channelEntity) {
        validateChannel(channelEntity);
        rejectMultiKeyChannel(channelEntity);
        GoogleStreamingTtsSettings settings = parseSettings(readSettings(channelEntity.getSettings()));
        String credentialsJson = channelKeyCodec.decode(channelEntity);
        VertexAiServiceAccountToken token = accessTokenService.getAccessToken(channelEntity.getId(), credentialsJson);
        GoogleGrpcCallConfig callConfig = new GoogleGrpcCallConfig(settings.getEndpoint(), token.getAccessToken(),
                settings.getDeadlineSeconds(), true);
        GoogleStreamingTtsStartRequest startRequest = new GoogleStreamingTtsStartRequest(settings.getLanguageCode(),
                settings.getVoiceName(), settings.getModelName(), PCM_SAMPLE_RATE_HERTZ, settings.getSpeakingRate());
        return new GoogleStreamingTtsChannelConfig(callConfig, startRequest);
    }

    private void validateChannel(ChannelEntity channelEntity) {
        if (channelEntity == null || channelEntity.getId() == null
                || !Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(channelEntity.getType())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS requires a Vertex AI channel");
        }
    }

    private void rejectMultiKeyChannel(ChannelEntity channelEntity) {
        try {
            String channelInfo = channelEntity.getChannelInfo();
            if (channelInfo == null || channelInfo.isBlank()) return;
            JsonNode root = objectMapper.readTree(channelInfo);
            if (!root.isObject() || root.path("is_multi_key").asBoolean(false)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                        "Google streaming TTS does not support multi-key channels");
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS channel info is invalid");
        }
    }

    private JsonNode readSettings(String settingsJson) {
        if (settingsJson == null || settingsJson.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS settings are required");
        }
        try {
            JsonNode root = objectMapper.readTree(settingsJson);
            JsonNode settings = root.get(SETTINGS_FIELD);
            if (settings == null || !settings.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS settings are required");
            }
            return settings;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS settings are invalid");
        }
    }

    private GoogleStreamingTtsSettings parseSettings(JsonNode settings) {
        if (!settings.path("enabled").asBoolean(false)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS is not enabled for channel");
        }
        String endpoint = readText(settings, "endpoint", DEFAULT_ENDPOINT);
        int deadlineSeconds = settings.path("deadline_seconds").asInt(DEFAULT_DEADLINE_SECONDS);
        double speakingRate = settings.path("speaking_rate").asDouble(1.0);
        if (deadlineSeconds < 1 || deadlineSeconds > DEFAULT_DEADLINE_SECONDS || speakingRate < 0.25 || speakingRate > 2.0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS settings are invalid");
        }
        if (!endpoint.matches("^[A-Za-z0-9.-]+:[0-9]{1,5}$")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS endpoint is invalid");
        }
        int port = Integer.parseInt(endpoint.substring(endpoint.lastIndexOf(':') + 1));
        if (port < 1 || port > 65_535) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS endpoint is invalid");
        }
        return new GoogleStreamingTtsSettings(endpoint, readText(settings, "language_code", DEFAULT_LANGUAGE_CODE),
                readText(settings, "voice_name", DEFAULT_VOICE_NAME), readText(settings, "model_name", ""),
                deadlineSeconds, speakingRate);
    }

    private String readText(JsonNode settings, String fieldName, String defaultValue) {
        JsonNode value = settings.get(fieldName);
        return value == null || value.asText().isBlank() ? defaultValue : value.asText().trim();
    }
}
