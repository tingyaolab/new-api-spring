package com.tingyao.ai.newapi.domain.channel.multikey;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.channel.ChannelPayloadRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelUpdateRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 处理多 Key 渠道的输入规范化、追加与状态元数据。 */
@Service
public class ChannelMultiKeyCommandSupport {

    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;

    public ChannelMultiKeyCommandSupport(ObjectMapper objectMapper, ChannelKeyCodec channelKeyCodec) {
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
    }

    public List<String> resolveCreationKeys(ChannelPayloadRequest request, String mode) {
        String requiredKey = requireKey(request.getKey());
        if (ChannelConstants.DEFAULT_CREATE_MODE.equals(mode)) {
            return List.of(requiredKey);
        }
        List<String> keys = splitKeysForChannel(request, requiredKey);
        if ("multi_to_single".equals(mode)) {
            return List.of(String.join("\n", keys));
        }
        return keys;
    }

    public int countInputKeys(ChannelPayloadRequest request) {
        return splitKeysForChannel(request, requireKey(request.getKey())).size();
    }

    public String buildMultiKeyChannelInfo(String value, int keySize, String multiKeyMode) {
        Map<String, Object> channelInfo = readChannelInfo(value);
        channelInfo.put("is_multi_key", true);
        channelInfo.put("multi_key_size", keySize);
        channelInfo.put("multi_key_mode", normalizeMultiKeyMode(multiKeyMode));
        channelInfo.putIfAbsent("multi_key_polling_index", 0);
        return writeChannelInfo(channelInfo);
    }

    public Map<String, Object> readChannelInfo(String value) {
        if (value == null || value.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            JsonNode rootNode = objectMapper.readTree(value);
            if (rootNode == null || !rootNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel channel_info must be a JSON object");
            }
            return objectMapper.convertValue(rootNode, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel channel_info must be valid JSON");
        }
    }

    public void applyRequestedMultiKeyMode(Map<String, Object> channelInfo, String multiKeyMode) {
        if (normalizeNullableText(multiKeyMode) != null) {
            channelInfo.put("multi_key_mode", normalizeMultiKeyMode(multiKeyMode));
        }
    }

    public boolean isMultiKey(Map<String, Object> channelInfo) {
        Object value = channelInfo.get("is_multi_key");
        return value instanceof Boolean booleanValue && booleanValue;
    }

    public String appendMultiKeys(ChannelEntity channelEntity, ChannelUpdateRequest request, String newKey) {
        ChannelPayloadRequest effectiveRequest = toEffectivePayload(channelEntity, request);
        List<String> existingKeys = splitKeysForChannel(effectiveRequest, channelKeyCodec.decode(channelEntity));
        List<String> appendedKeys = splitKeysForChannel(effectiveRequest, newKey);
        for (String appendedKey : appendedKeys) {
            if (!existingKeys.contains(appendedKey)) {
                existingKeys.add(appendedKey);
            }
        }
        return String.join("\n", existingKeys);
    }

    public List<String> splitKeysForChannel(ChannelPayloadRequest request, String key) {
        if (!isVertexJsonKeyMode(request.getType(), request.getSettings())) {
            return splitLineKeys(key);
        }
        try {
            JsonNode rootNode = objectMapper.readTree(key);
            if (!rootNode.isArray()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI multi-key must be a JSON array");
            }
            List<String> keys = new ArrayList<>();
            for (JsonNode item : rootNode) {
                keys.add(item.toString());
            }
            if (keys.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel key is required");
            }
            return keys;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI multi-key must be a JSON array");
        }
    }

    public String writeChannelInfo(Map<String, Object> channelInfo) {
        try {
            return objectMapper.writeValueAsString(channelInfo);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize channel info");
        }
    }

    private ChannelPayloadRequest toEffectivePayload(ChannelEntity channelEntity, ChannelUpdateRequest request) {
        ChannelPayloadRequest effectiveRequest = new ChannelPayloadRequest();
        effectiveRequest.setType(request.getType() == null ? channelEntity.getType() : request.getType());
        effectiveRequest.setSettings(request.getSettings() == null ? channelEntity.getSettings() : request.getSettings());
        return effectiveRequest;
    }

    private List<String> splitLineKeys(String key) {
        List<String> keys = new ArrayList<>();
        for (String segment : key.split("\\R")) {
            String normalizedKey = normalizeNullableText(segment);
            if (normalizedKey != null) {
                keys.add(normalizedKey);
            }
        }
        return keys.isEmpty() ? List.of(key) : keys;
    }

    private boolean isVertexJsonKeyMode(Integer type, String settings) {
        if (!Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(type)) {
            return false;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(settings == null || settings.isBlank() ? "{}" : settings);
            JsonNode keyTypeNode = rootNode.get("vertex_key_type");
            return keyTypeNode == null || !"api_key".equals(keyTypeNode.asText());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel settings must be valid JSON");
        }
    }

    private String normalizeMultiKeyMode(String value) {
        String normalizedValue = normalizeNullableText(value);
        if (normalizedValue == null) {
            return "random";
        }
        if (!"random".equals(normalizedValue) && !"polling".equals(normalizedValue)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported multi-key mode");
        }
        return normalizedValue;
    }

    private String requireKey(String key) {
        String normalizedKey = normalizeNullableText(key);
        if (normalizedKey == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel key is required");
        }
        return normalizedKey;
    }

    private String normalizeNullableText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }
}
