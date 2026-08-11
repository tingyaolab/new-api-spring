package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

/** 读取 Go gemini 全局配置中的版本、安全与图像模型设置。 */
@Service
public class GeminiSettingsResolver {

    private static final String GEMINI_OPTION = "gemini";
    private static final String DEFAULT_API_VERSION = "v1beta";
    private static final String DEFAULT_SAFETY_THRESHOLD = "OFF";
    /** Go 默认思考预算占输出上限的比例。 */
    private static final double DEFAULT_THINKING_BUDGET_PERCENTAGE = 0.6d;

    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public GeminiSettingsResolver(OptionService optionService, ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public String resolveApiVersion(String model) {
        JsonNode versionSettings = readSettings().path("version_settings");
        String configuredVersion = readStringSetting(versionSettings, model);
        if (configuredVersion != null) {
            return configuredVersion;
        }
        configuredVersion = readStringSetting(versionSettings, "default");
        return configuredVersion == null ? DEFAULT_API_VERSION : configuredVersion;
    }

    public String resolveSafetyThreshold(String category) {
        JsonNode safetySettings = readSettings().path("safety_settings");
        String configuredThreshold = readStringSetting(safetySettings, category);
        if (configuredThreshold != null) {
            return configuredThreshold;
        }
        configuredThreshold = readStringSetting(safetySettings, "default");
        return configuredThreshold == null ? DEFAULT_SAFETY_THRESHOLD : configuredThreshold;
    }

    public boolean isImagineModel(String model) {
        JsonNode supportedModels = readSettings().path("supported_imagine_models");
        if (!supportedModels.isArray() || model == null || model.isBlank()) {
            return false;
        }
        for (JsonNode supportedModel : supportedModels) {
            if (model.equals(supportedModel.asText())) {
                return true;
            }
        }
        return false;
    }

    /** 是否启用模型后缀思考适配。 */
    public boolean isThinkingAdapterEnabled() {
        return readSettings().path("thinking_adapter_enabled").asBoolean(false);
    }

    /** 读取思考预算比例，非法配置回退 Go 默认值。 */
    public double resolveThinkingBudgetPercentage() {
        JsonNode value = readSettings().get("thinking_adapter_budget_tokens_percentage");
        if (value == null || !value.isNumber() || value.asDouble() < 0) {
            return DEFAULT_THINKING_BUDGET_PERCENTAGE;
        }
        return value.asDouble();
    }

    /** 是否为模型响应补充函数调用思考签名。 */
    public boolean isFunctionCallThoughtSignatureEnabled() {
        return readSettings().path("function_call_thought_signature_enabled").asBoolean(true);
    }

    private JsonNode readSettings() {
        String value = optionService.getValue(GEMINI_OPTION).orElse("");
        if (value.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode settings = objectMapper.readTree(value);
            return settings != null && settings.isObject() ? settings : objectMapper.createObjectNode();
        } catch (Exception exception) {
            // 配置损坏时回退 Go 默认值，不能阻断已有 Gemini 渠道。
            return objectMapper.createObjectNode();
        }
    }

    private String readStringSetting(JsonNode settings, String key) {
        if (settings == null || !settings.isObject() || key == null || key.isBlank()) {
            return null;
        }
        String value = settings.path(key).asText();
        return value.isBlank() ? null : value;
    }
}
