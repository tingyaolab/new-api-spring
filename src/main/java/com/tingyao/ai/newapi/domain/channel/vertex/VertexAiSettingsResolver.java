package com.tingyao.ai.newapi.domain.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Service;
@Service
public class VertexAiSettingsResolver {

    private static final String DEFAULT_REGION = "global";

    private final ObjectMapper objectMapper;

    public VertexAiSettingsResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public boolean isVertexChannel(ChannelEntity channelEntity) {
        return channelEntity != null
                && Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(channelEntity.getType());
    }

    public VertexAiRequestMode resolveRequestMode(String modelName) {
        String normalizedModelName = modelName == null ? "" : modelName.trim().toLowerCase();
        if (normalizedModelName.startsWith("claude")) {
            return VertexAiRequestMode.CLAUDE;
        }
        if (normalizedModelName.contains("llama") || normalizedModelName.contains("-maas")) {
            return VertexAiRequestMode.OPEN_SOURCE;
        }
        return VertexAiRequestMode.GEMINI;
    }

    public VertexAiChannelSettings resolve(ChannelEntity channelEntity, String modelName) {
        if (!isVertexChannel(channelEntity)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex AI channel is required");
        }
        return new VertexAiChannelSettings(resolveKeyType(channelEntity), resolveRegion(channelEntity, modelName));
    }

    private String resolveKeyType(ChannelEntity channelEntity) {
        String settings = channelEntity.getSettings();
        if (settings == null || settings.isBlank()) {
            return VertexAiConstants.KEY_TYPE_JSON;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(settings);
            JsonNode keyTypeNode = rootNode.get("vertex_key_type");
            if (keyTypeNode == null || keyTypeNode.asText().isBlank()) {
                return VertexAiConstants.KEY_TYPE_JSON;
            }
            String keyType = keyTypeNode.asText().trim();
            if (VertexAiConstants.KEY_TYPE_API_KEY.equals(keyType) || VertexAiConstants.KEY_TYPE_JSON.equals(keyType)) {
                return keyType;
            }
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported Vertex AI key type");
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI settings is invalid");
        }
    }

    private String resolveRegion(ChannelEntity channelEntity, String modelName) {
        String other = channelEntity.getOther();
        if (other == null || other.isBlank()) {
            return DEFAULT_REGION;
        }
        String trimmedOther = other.trim();
        if (!trimmedOther.startsWith("{")) {
            return trimmedOther;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(trimmedOther);
            JsonNode modelRegionNode = rootNode.get(modelName);
            if (modelRegionNode != null && !modelRegionNode.asText().isBlank()) {
                return modelRegionNode.asText().trim();
            }
            JsonNode defaultRegionNode = rootNode.get("default");
            if (defaultRegionNode != null && !defaultRegionNode.asText().isBlank()) {
                return defaultRegionNode.asText().trim();
            }
            return DEFAULT_REGION;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI region settings is invalid");
        }
    }
}
