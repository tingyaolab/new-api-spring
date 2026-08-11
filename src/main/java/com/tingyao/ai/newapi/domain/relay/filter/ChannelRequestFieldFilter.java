package com.tingyao.ai.newapi.domain.relay.filter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Component;

/** 按渠道其他设置移除默认禁止透传的请求字段。 */
@Component
public class ChannelRequestFieldFilter {

    private final ObjectMapper objectMapper;

    public ChannelRequestFieldFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode filter(ChannelEntity channel, JsonNode requestBody) {
        if (!(requestBody instanceof ObjectNode requestObject) || isPassThroughEnabled(channel)) {
            return requestBody;
        }
        JsonNode otherSettings = readOtherSettings(channel);
        removeUnlessEnabled(requestObject, otherSettings, "service_tier", "allow_service_tier");
        removeUnlessEnabled(requestObject, otherSettings, "inference_geo", "allow_inference_geo");
        removeUnlessEnabled(requestObject, otherSettings, "speed", "allow_speed");
        removeUnlessEnabled(requestObject, otherSettings, "safety_identifier", "allow_safety_identifier");
        if (otherSettings.path("disable_store").asBoolean(false)) {
            requestObject.remove("store");
        }
        if (!otherSettings.path("allow_include_obfuscation").asBoolean(false)
                && requestObject.path("stream_options") instanceof ObjectNode streamOptions) {
            streamOptions.remove("include_obfuscation");
        }
        return requestObject;
    }

    private void removeUnlessEnabled(ObjectNode requestObject, JsonNode settings, String field, String settingField) {
        if (!settings.path(settingField).asBoolean(false)) {
            requestObject.remove(field);
        }
    }

    private boolean isPassThroughEnabled(ChannelEntity channel) {
        JsonNode setting = readObject(channel == null ? null : channel.getSetting());
        return setting.path("pass_through_body_enabled").asBoolean(false);
    }

    private JsonNode readOtherSettings(ChannelEntity channel) {
        return readObject(channel == null ? null : channel.getOther());
    }

    private JsonNode readObject(String source) {
        if (source == null || source.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(source);
            return node != null && node.isObject() ? node : objectMapper.createObjectNode();
        } catch (Exception exception) {
            return objectMapper.createObjectNode();
        }
    }
}
