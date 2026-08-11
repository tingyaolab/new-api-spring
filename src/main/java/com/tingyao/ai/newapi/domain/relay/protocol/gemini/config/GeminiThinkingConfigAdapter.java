package com.tingyao.ai.newapi.domain.relay.protocol.gemini.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import java.util.List;
import org.springframework.stereotype.Component;

/** 按 Go 的模型后缀规则生成 Gemini thinkingConfig。 */
@Component
public class GeminiThinkingConfigAdapter {

    /** Gemini 2.5 Pro 最小思考预算。 */
    private static final int PRO_MIN_BUDGET = 128;
    /** Gemini 2.5 Pro 最大思考预算。 */
    private static final int PRO_MAX_BUDGET = 32768;
    /** Gemini Flash 最大思考预算。 */
    private static final int FLASH_MAX_BUDGET = 24576;
    /** Gemini Flash Lite 最小思考预算。 */
    private static final int FLASH_LITE_MIN_BUDGET = 512;
    /** 支持的推理强度模型后缀。 */
    private static final List<String> EFFORT_LEVELS =
            List.of("max", "xhigh", "high", "medium", "low", "minimal");

    private final GeminiSettingsResolver settingsResolver;

    public GeminiThinkingConfigAdapter(GeminiSettingsResolver settingsResolver) {
        this.settingsResolver = settingsResolver;
    }

    public void apply(String model, JsonNode openAiRequest, ObjectNode generationConfig) {
        if (!settingsResolver.isThinkingAdapterEnabled() || model == null || model.isBlank()) {
            return;
        }
        // 后缀优先级必须与 Go 保持一致，显式预算最高。
        int thinkingMarker = model.indexOf("-thinking-");
        if (thinkingMarker >= 0) {
            applyExplicitBudget(model, model.substring(thinkingMarker + "-thinking-".length()), generationConfig);
            return;
        }
        if (model.endsWith("-thinking")) {
            applyThinkingSuffix(model, openAiRequest, generationConfig);
            return;
        }
        if (model.endsWith("-nothinking")) {
            if (!isNewProModel(model)) {
                generationConfig.putObject("thinkingConfig").put("thinkingBudget", 0);
            }
            return;
        }
        applyEffortSuffix(model, generationConfig);
    }

    private void applyExplicitBudget(String model, String rawBudget, ObjectNode generationConfig) {
        try {
            int budget = Integer.parseInt(rawBudget);
            ObjectNode thinkingConfig = generationConfig.putObject("thinkingConfig");
            thinkingConfig.put("thinkingBudget", clampBudget(model, budget));
            thinkingConfig.put("includeThoughts", true);
        } catch (NumberFormatException exception) {
            // 非法后缀保持 Gemini 原生模型名语义，不生成猜测配置。
        }
    }

    private void applyThinkingSuffix(String model, JsonNode openAiRequest, ObjectNode generationConfig) {
        ObjectNode thinkingConfig = generationConfig.putObject("thinkingConfig");
        thinkingConfig.put("includeThoughts", true);
        if (isUnsupportedPreview(model)) {
            return;
        }
        int maxOutputTokens = generationConfig.path("maxOutputTokens").asInt();
        if (maxOutputTokens > 0) {
            int budget = (int) (settingsResolver.resolveThinkingBudgetPercentage() * maxOutputTokens);
            thinkingConfig.put("thinkingBudget", clampBudget(model, budget));
            return;
        }
        String reasoningEffort = openAiRequest.path("reasoning_effort").asText();
        thinkingConfig.put("thinkingBudget", clampEffortBudget(model, reasoningEffort));
    }

    private void applyEffortSuffix(String model, ObjectNode generationConfig) {
        for (String effortLevel : EFFORT_LEVELS) {
            if (model.endsWith("-" + effortLevel)) {
                ObjectNode thinkingConfig = generationConfig.putObject("thinkingConfig");
                thinkingConfig.put("includeThoughts", true);
                thinkingConfig.put("thinkingLevel", effortLevel);
                return;
            }
        }
    }

    private int clampEffortBudget(String model, String effort) {
        int maxBudget = isNewProModel(model) ? PRO_MAX_BUDGET : FLASH_MAX_BUDGET;
        int budget = switch (effort) {
            case "high" -> maxBudget * 80 / 100;
            case "medium" -> maxBudget * 50 / 100;
            case "low" -> maxBudget * 20 / 100;
            case "minimal" -> maxBudget * 5 / 100;
            default -> maxBudget;
        };
        return clampBudget(model, budget);
    }

    private int clampBudget(String model, int budget) {
        if (model.startsWith("gemini-2.5-flash-lite")) {
            return Math.max(FLASH_LITE_MIN_BUDGET, Math.min(budget, FLASH_MAX_BUDGET));
        }
        if (isNewProModel(model)) {
            return Math.max(PRO_MIN_BUDGET, Math.min(budget, PRO_MAX_BUDGET));
        }
        return Math.max(0, Math.min(budget, FLASH_MAX_BUDGET));
    }

    private boolean isNewProModel(String model) {
        return model.startsWith("gemini-2.5-pro") && !isUnsupportedPreview(model);
    }

    private boolean isUnsupportedPreview(String model) {
        return model.startsWith("gemini-2.5-pro-preview-05-06")
                || model.startsWith("gemini-2.5-pro-preview-03-25");
    }
}
