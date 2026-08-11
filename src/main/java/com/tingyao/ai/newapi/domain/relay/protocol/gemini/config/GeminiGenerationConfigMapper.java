package com.tingyao.ai.newapi.domain.relay.protocol.gemini.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.schema.GeminiSchemaCleaner;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 统一映射 Gemini 生成参数与 OpenAI 扩展参数。 */
@Component
public class GeminiGenerationConfigMapper {

    /** Gemini 最多接受五个停止序列。 */
    private static final int MAX_STOP_SEQUENCES = 5;

    private final GeminiSettingsResolver settingsResolver;
    private final GeminiSchemaCleaner schemaCleaner;
    private final GeminiThinkingConfigAdapter thinkingConfigAdapter;

    public GeminiGenerationConfigMapper(GeminiSettingsResolver settingsResolver,
                                         GeminiSchemaCleaner schemaCleaner,
                                         GeminiThinkingConfigAdapter thinkingConfigAdapter) {
        this.settingsResolver = settingsResolver;
        this.schemaCleaner = schemaCleaner;
        this.thinkingConfigAdapter = thinkingConfigAdapter;
    }

    public void append(RelayContext relayContext, ObjectNode source, ObjectNode target) {
        // OpenAI 标准参数先映射，再叠加 Gemini 专属配置。
        ObjectNode generationConfig = target.putObject("generationConfig");
        copyNumber(source, generationConfig, "temperature", "temperature", false);
        copyNumber(source, generationConfig, "top_p", "topP", true);
        appendMaxOutputTokens(source, generationConfig);
        appendSeed(source, generationConfig);
        appendStopSequences(source.get("stop"), generationConfig);
        appendResponseFormat(source.get("response_format"), generationConfig);

        String model = relayContext == null ? "" : relayContext.getUpstreamModel();
        model = model == null ? "" : model;
        if (settingsResolver.isImagineModel(model)) {
            ArrayNode modalities = generationConfig.putArray("responseModalities");
            modalities.add("TEXT");
            modalities.add("IMAGE");
        }
        boolean hasGoogleConfig = appendGoogleConfig(source.path("extra_body").path("google"), generationConfig);
        if (!hasGoogleConfig && !model.endsWith("-nothinking")) {
            thinkingConfigAdapter.apply(model, source, generationConfig);
        }
    }

    private void appendMaxOutputTokens(ObjectNode source, ObjectNode target) {
        // 与 Go GetMaxTokens 保持一致，新字段优先于兼容字段。
        JsonNode value = source.get("max_completion_tokens");
        if (value == null || !value.canConvertToInt() || value.intValue() <= 0) {
            value = source.get("max_tokens");
        }
        if (value != null && value.canConvertToInt() && value.intValue() > 0) {
            target.put("maxOutputTokens", value.intValue());
        }
    }

    private void appendSeed(ObjectNode source, ObjectNode target) {
        JsonNode seed = source.get("seed");
        if (seed != null && seed.canConvertToInt() && seed.intValue() != 0) {
            target.put("seed", seed.intValue());
        }
    }

    private void appendResponseFormat(JsonNode responseFormat, ObjectNode target) {
        if (responseFormat == null || !responseFormat.isObject()) {
            return;
        }
        String type = responseFormat.path("type").asText();
        if (!"json_object".equals(type) && !"json_schema".equals(type)) {
            return;
        }
        // JSON Schema 需要先剔除 Gemini 不支持的关键字。
        target.put("responseMimeType", "application/json");
        JsonNode schema = responseFormat.path("json_schema").path("schema");
        if ("json_schema".equals(type) && schema.isObject()) {
            target.set("responseSchema", schemaCleaner.clean(schema));
        }
    }

    private boolean appendGoogleConfig(JsonNode google, ObjectNode target) {
        if (!google.isObject()) {
            return false;
        }
        // Go 明确拒绝驼峰键，避免调用方误以为配置已生效。
        rejectCamelCase(google.path("thinking_config"), "thinkingBudget", "includeThoughts", "thinkingLevel");
        rejectCamelCase(google.path("image_config"), "aspectRatio", "imageSize");
        appendThinkingConfig(google.path("thinking_config"), target);
        appendImageConfig(google.path("image_config"), target);
        return true;
    }

    private void appendThinkingConfig(JsonNode source, ObjectNode target) {
        if (!source.isObject()) {
            return;
        }
        ObjectNode thinkingConfig = target.putObject("thinkingConfig");
        copyInteger(source, thinkingConfig, "thinking_budget", "thinkingBudget");
        copyBoolean(source, thinkingConfig, "include_thoughts", "includeThoughts");
        copyText(source, thinkingConfig, "thinking_level", "thinkingLevel");
    }

    private void appendImageConfig(JsonNode source, ObjectNode target) {
        if (!source.isObject()) {
            return;
        }
        ObjectNode imageConfig = target.putObject("imageConfig");
        copyText(source, imageConfig, "aspect_ratio", "aspectRatio");
        copyText(source, imageConfig, "image_size", "imageSize");
    }

    private void rejectCamelCase(JsonNode source, String... fieldNames) {
        if (!source.isObject()) {
            return;
        }
        for (String fieldName : fieldNames) {
            if (source.has(fieldName)) {
                throw invalidInput();
            }
        }
    }

    private void appendStopSequences(JsonNode stopNode, ObjectNode target) {
        List<String> stops = readStops(stopNode);
        if (stops.isEmpty()) {
            return;
        }
        ArrayNode targetStops = target.putArray("stopSequences");
        for (int index = 0; index < Math.min(stops.size(), MAX_STOP_SEQUENCES); index++) {
            targetStops.add(stops.get(index));
        }
    }

    private List<String> readStops(JsonNode stopNode) {
        List<String> stops = new ArrayList<>();
        if (stopNode == null || stopNode.isNull()) {
            return stops;
        }
        if (stopNode.isTextual()) {
            addStop(stops, stopNode);
            return stops;
        }
        if (stopNode.isArray()) {
            for (JsonNode item : stopNode) {
                addStop(stops, item);
            }
        }
        return stops;
    }

    private void addStop(List<String> stops, JsonNode value) {
        if (value.isTextual() && !value.asText().isEmpty()) {
            stops.add(value.asText());
        }
    }

    private void copyNumber(JsonNode source, ObjectNode target, String sourceField,
                            String targetField, boolean positiveOnly) {
        JsonNode value = source.get(sourceField);
        if (value != null && value.isNumber() && (!positiveOnly || value.asDouble() > 0)) {
            target.set(targetField, value.deepCopy());
        }
    }

    private void copyInteger(JsonNode source, ObjectNode target, String sourceField, String targetField) {
        JsonNode value = source.get(sourceField);
        if (value != null && value.canConvertToInt()) {
            target.put(targetField, value.intValue());
        }
    }

    private void copyBoolean(JsonNode source, ObjectNode target, String sourceField, String targetField) {
        JsonNode value = source.get(sourceField);
        if (value != null && value.isBoolean()) {
            target.put(targetField, value.booleanValue());
        }
    }

    private void copyText(JsonNode source, ObjectNode target, String sourceField, String targetField) {
        JsonNode value = source.get(sourceField);
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            target.put(targetField, value.asText());
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
