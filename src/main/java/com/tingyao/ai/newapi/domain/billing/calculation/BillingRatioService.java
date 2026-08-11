package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.PricingRatioSnapshot;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GroupRatioSettingOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BillingRatioService {

    private static final BigDecimal CLAUDE_CACHE_CREATION_1H_MULTIPLIER = new BigDecimal("1.6");

    private static final String OPTION_MODEL_RATIO = "ModelRatio";
    private static final String OPTION_MODEL_PRICE = "ModelPrice";
    private static final String OPTION_BILLING_MODE = "billing_setting.billing_mode";
    private static final String OPTION_BILLING_EXPR = "billing_setting.billing_expr";
    private static final String BILLING_MODE_TIERED_EXPR = "tiered_expr";
    private static final String OPTION_GROUP_RATIO = "GroupRatio";
    private static final String OPTION_COMPLETION_RATIO = "CompletionRatio";
    private static final String OPTION_CACHE_RATIO = "CacheRatio";
    private static final String OPTION_CREATE_CACHE_RATIO = "CreateCacheRatio";
    private static final String OPTION_IMAGE_RATIO = "ImageRatio";
    private static final String OPTION_AUDIO_RATIO = "AudioRatio";
    private static final String OPTION_AUDIO_COMPLETION_RATIO = "AudioCompletionRatio";
    private static final String DEFAULT_GROUP_RATIO_JSON = "{\"default\":1}";
    private static final String DEFAULT_COMPLETION_RATIO_JSON = "{\"gpt-4-gizmo-*\":2,\"gpt-4o-gizmo-*\":3,\"gpt-4-all\":2,\"gpt-image-1\":8}";
    private static final String DEFAULT_IMAGE_RATIO_JSON = "{\"gpt-image-1\":2}";
    private static final String DEFAULT_EMPTY_RATIO_JSON = "{}";
    private static final BigDecimal UNCONFIGURED_MODEL_RATIO = new BigDecimal("37.5");

    private final OptionService optionService;
    private final BillingDisplaySettingService billingDisplaySettingService;
    private final DefaultModelRatioProvider defaultModelRatioProvider;
    private final ObjectMapper objectMapper;
    private final ModelNameMatchingNormalizer modelNameMatchingNormalizer;

    public BillingRatioService(OptionService optionService,
                               BillingDisplaySettingService billingDisplaySettingService,
                               DefaultModelRatioProvider defaultModelRatioProvider,
                               ObjectMapper objectMapper,
                               ModelNameMatchingNormalizer modelNameMatchingNormalizer) {
        this.optionService = optionService;
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.defaultModelRatioProvider = defaultModelRatioProvider;
        this.objectMapper = objectMapper;
        this.modelNameMatchingNormalizer = modelNameMatchingNormalizer;
    }

    public BillingRatioSnapshot resolve(String modelName, String group) {
        String normalizedModelName = normalizeRequired(modelName, "Billing model name is required");
        // Go 只归并模型、价格、输出和音频倍率，缓存与图片倍率保持精确模型名。
        String matchingModelName = modelNameMatchingNormalizer.normalize(normalizedModelName);
        BigDecimal cacheCreationRatio = resolveOptionalRatio(
                OPTION_CREATE_CACHE_RATIO, normalizedModelName, DEFAULT_EMPTY_RATIO_JSON, new BigDecimal("1.25"));
        RatioResolution audioRatio = resolveOptionalRatioWithConfigured(
                OPTION_AUDIO_RATIO, matchingModelName, DEFAULT_EMPTY_RATIO_JSON, BigDecimal.ONE);
        RatioResolution audioCompletionRatio = resolveOptionalRatioWithConfigured(
                OPTION_AUDIO_COMPLETION_RATIO, matchingModelName, DEFAULT_EMPTY_RATIO_JSON, BigDecimal.ONE);
        RatioResolution modelPrice = resolveOptionalRatioWithConfigured(
                OPTION_MODEL_PRICE, matchingModelName, DEFAULT_EMPTY_RATIO_JSON, BigDecimal.ZERO);
        TieredExpressionResolution tieredExpression = resolveTieredExpression(normalizedModelName);
        return new BillingRatioSnapshot(
                modelPrice.configured() || tieredExpression.configured()
                        ? BigDecimal.ZERO : resolveModelRatio(matchingModelName),
                resolveGroupRatio(group),
                resolveOptionalRatio(
                        OPTION_COMPLETION_RATIO, matchingModelName, DEFAULT_COMPLETION_RATIO_JSON, BigDecimal.ONE),
                resolveOptionalRatio(
                        OPTION_CACHE_RATIO, normalizedModelName, DEFAULT_EMPTY_RATIO_JSON, BigDecimal.ONE),
                cacheCreationRatio,
                cacheCreationRatio,
                cacheCreationRatio.multiply(CLAUDE_CACHE_CREATION_1H_MULTIPLIER),
                resolveOptionalRatio(
                        OPTION_IMAGE_RATIO, normalizedModelName, DEFAULT_IMAGE_RATIO_JSON, BigDecimal.ONE),
                resolveGeminiInputAudioPrice(normalizedModelName),
                audioRatio.ratio(),
                audioCompletionRatio.ratio(),
                audioRatio.configured(),
                audioCompletionRatio.configured(),
                modelPrice.configured(),
                modelPrice.ratio(),
                tieredExpression.configured(),
                tieredExpression.expression(),
                BigDecimal.valueOf(billingDisplaySettingService.getSettings().getQuotaPerUnit())
        );
    }

    public BigDecimal resolveGroupRatio(String group) {
        String normalizedGroup = normalizeRequired(group, "Billing group is required");
        Map<String, BigDecimal> ratios = readRatioMap(
                optionService.getValue(OPTION_GROUP_RATIO).orElse(DEFAULT_GROUP_RATIO_JSON),
                OPTION_GROUP_RATIO
        );
        return ratios.getOrDefault(normalizedGroup, ratios.getOrDefault("default", BigDecimal.ONE));
    }

    /** 返回配置中定义的全部计费分组。 */
    public List<String> listConfiguredGroups() {
        Map<String, BigDecimal> ratios = readRatioMap(
                optionService.getValue(OPTION_GROUP_RATIO).orElse(DEFAULT_GROUP_RATIO_JSON),
                OPTION_GROUP_RATIO
        );
        return new ArrayList<>(ratios.keySet());
    }

    /** 按 Go Pricing 规则读取模型倍率，不引入请求分组。 */
    public PricingRatioSnapshot resolvePricingRatio(String modelName) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        String matchedModel = modelNameMatchingNormalizer.normalize(normalizedModel);
        RatioResolution modelPrice = resolveConfiguredRatio(OPTION_MODEL_PRICE, matchedModel, DEFAULT_EMPTY_RATIO_JSON);
        RatioResolution modelRatio = resolveConfiguredRatio(
                OPTION_MODEL_RATIO, matchedModel, defaultModelRatioProvider.getDefaultModelRatioJson());
        RatioResolution completionRatio = resolveConfiguredRatio(
                OPTION_COMPLETION_RATIO, matchedModel, DEFAULT_COMPLETION_RATIO_JSON);
        TieredExpressionResolution tieredExpression = resolveTieredExpression(normalizedModel);

        return new PricingRatioSnapshot(
                modelPrice.configured() ? 1 : 0,
                modelPrice.configured() ? BigDecimal.ZERO
                        : (modelRatio.configured() ? modelRatio.ratio() : UNCONFIGURED_MODEL_RATIO),
                modelPrice.configured() ? modelPrice.ratio() : BigDecimal.ZERO,
                modelPrice.configured() ? BigDecimal.ZERO
                        : (completionRatio.configured() ? completionRatio.ratio() : BigDecimal.ONE),
                resolveConfiguredRatio(OPTION_CACHE_RATIO, matchedModel, DEFAULT_EMPTY_RATIO_JSON).configuredRatio(),
                resolveConfiguredRatio(OPTION_CREATE_CACHE_RATIO, matchedModel, DEFAULT_EMPTY_RATIO_JSON).configuredRatio(),
                resolveConfiguredRatio(OPTION_IMAGE_RATIO, normalizedModel, DEFAULT_IMAGE_RATIO_JSON).configuredRatio(),
                resolveConfiguredRatio(OPTION_AUDIO_RATIO, matchedModel, DEFAULT_EMPTY_RATIO_JSON).configuredRatio(),
                resolveConfiguredRatio(OPTION_AUDIO_COMPLETION_RATIO, matchedModel, DEFAULT_EMPTY_RATIO_JSON).configuredRatio(),
                tieredExpression.configured() ? BILLING_MODE_TIERED_EXPR : null,
                tieredExpression.configured() ? tieredExpression.expression() : null
        );
    }

    public Map<String, BigDecimal> resolveGroupRatios(String userGroup) {
        Map<String, BigDecimal> ratios = new LinkedHashMap<>(readRatioMap(
                optionService.getValue(OPTION_GROUP_RATIO).orElse(DEFAULT_GROUP_RATIO_JSON), OPTION_GROUP_RATIO));
        if (userGroup == null || userGroup.isBlank()) {
            return ratios;
        }
        String value = optionService.getValue(GroupRatioSettingOptionKeys.GROUP_GROUP_RATIO).orElse("{}");
        try {
            Map<String, Map<String, BigDecimal>> specialRatios = objectMapper.readValue(value, new TypeReference<>() { });
            Map<String, BigDecimal> userRatios = specialRatios == null ? null : specialRatios.get(userGroup.trim());
            if (userRatios != null) {
                ratios.putAll(userRatios);
            }
            return ratios;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "GroupGroupRatio option is invalid");
        }
    }

    /** 按 Go 模型列表规则判断模型是否已具备可用计费配置。 */
    public boolean hasModelBillingConfig(String modelName) {
        if (modelName == null) {
            return false;
        }
        // 倍率和价格沿用 Go 的模型名归并规则，分层表达式仍按原始模型名读取。
        String matchedModelName = modelNameMatchingNormalizer.normalize(modelName);
        Map<String, BigDecimal> modelPrices = readRatioMap(
                optionService.getValue(OPTION_MODEL_PRICE).orElse(DEFAULT_EMPTY_RATIO_JSON),
                OPTION_MODEL_PRICE
        );
        if (containsPricingValue(modelPrices, matchedModelName)) {
            return true;
        }

        Map<String, BigDecimal> modelRatios = readRatioMap(
                optionService.getValue(OPTION_MODEL_RATIO).orElseGet(defaultModelRatioProvider::getDefaultModelRatioJson),
                OPTION_MODEL_RATIO
        );
        if (modelRatios.isEmpty()) {
            modelRatios = readRatioMap(defaultModelRatioProvider.getDefaultModelRatioJson(), OPTION_MODEL_RATIO);
        }
        if (containsPricingValue(modelRatios, matchedModelName)) {
            return true;
        }
        return hasTieredExpression(modelName);
    }

    private BigDecimal resolveModelRatio(String modelName) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        Map<String, BigDecimal> ratios = readRatioMap(
                optionService.getValue(OPTION_MODEL_RATIO).orElseGet(defaultModelRatioProvider::getDefaultModelRatioJson),
                OPTION_MODEL_RATIO
        );
        if (ratios.isEmpty()) {
            ratios = readRatioMap(defaultModelRatioProvider.getDefaultModelRatioJson(), OPTION_MODEL_RATIO);
        }
        BigDecimal modelRatio = ratios.get(normalizedModel);
        if (modelRatio == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model ratio is not configured");
        }
        return modelRatio;
    }

    private BigDecimal resolveOptionalRatio(String optionKey,
                                            String modelName,
                                            String defaultJson,
                                            BigDecimal defaultValue) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        Map<String, BigDecimal> ratios = readRatioMap(
                optionService.getValue(optionKey).orElse(defaultJson),
                optionKey
        );
        return ratios.getOrDefault(normalizedModel, defaultValue);
    }

    private RatioResolution resolveOptionalRatioWithConfigured(String optionKey,
                                                               String modelName,
                                                               String defaultJson,
                                                               BigDecimal defaultValue) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        Map<String, BigDecimal> ratios = readRatioMap(
                optionService.getValue(optionKey).orElse(defaultJson),
                optionKey
        );
        BigDecimal ratio = ratios.get(normalizedModel);
        return new RatioResolution(ratio == null ? defaultValue : ratio, ratio != null);
    }

    private RatioResolution resolveConfiguredRatio(String optionKey, String modelName, String defaultJson) {
        Map<String, BigDecimal> ratios = readRatioMap(optionService.getValue(optionKey).orElse(defaultJson), optionKey);
        if (OPTION_MODEL_RATIO.equals(optionKey) && ratios.isEmpty()) {
            ratios = readRatioMap(defaultJson, optionKey);
        }
        BigDecimal ratio = ratios.get(modelName);
        if (ratio == null && modelName.endsWith("-openai-compact")) {
            ratio = ratios.get("*-openai-compact");
        }
        return new RatioResolution(ratio == null ? BigDecimal.ZERO : ratio, ratio != null);
    }

    private static final class RatioResolution {
        private final BigDecimal ratio;
        private final boolean configured;

        private RatioResolution(BigDecimal ratio, boolean configured) {
            this.ratio = ratio;
            this.configured = configured;
        }

        private BigDecimal ratio() { return ratio; }
        private boolean configured() { return configured; }

        private BigDecimal configuredRatio() {
            return configured ? ratio : null;
        }
    }

    private TieredExpressionResolution resolveTieredExpression(String modelName) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        Map<String, String> modes = readStringMap(
                optionService.getValue(OPTION_BILLING_MODE).orElse(DEFAULT_EMPTY_RATIO_JSON),
                OPTION_BILLING_MODE
        );
        if (!BILLING_MODE_TIERED_EXPR.equals(modes.get(normalizedModel))) {
            return new TieredExpressionResolution(false, null);
        }
        Map<String, String> expressions = readStringMap(
                optionService.getValue(OPTION_BILLING_EXPR).orElse(DEFAULT_EMPTY_RATIO_JSON),
                OPTION_BILLING_EXPR
        );
        String expression = expressions.get(normalizedModel);
        return expression == null || expression.isBlank()
                ? new TieredExpressionResolution(false, null)
                : new TieredExpressionResolution(true, expression.trim());
    }

    private boolean hasTieredExpression(String modelName) {
        Map<String, String> modes = readStringMap(
                optionService.getValue(OPTION_BILLING_MODE).orElse(DEFAULT_EMPTY_RATIO_JSON),
                OPTION_BILLING_MODE
        );
        if (!BILLING_MODE_TIERED_EXPR.equals(modes.get(modelName))) {
            return false;
        }
        Map<String, String> expressions = readStringMap(
                optionService.getValue(OPTION_BILLING_EXPR).orElse(DEFAULT_EMPTY_RATIO_JSON),
                OPTION_BILLING_EXPR
        );
        String expression = expressions.get(modelName);
        return expression != null && !expression.isBlank();
    }

    private boolean containsPricingValue(Map<String, BigDecimal> pricingValues, String modelName) {
        if (pricingValues.containsKey(modelName)) {
            return true;
        }
        // compact 模型可复用统一的通配定价。
        return modelName.endsWith("-openai-compact") && pricingValues.containsKey("*-openai-compact");
    }

    private Map<String, String> readStringMap(String json, String optionKey) {
        try {
            return objectMapper.readValue(
                    json,
                    new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, String>>() {
                    }
            );
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, optionKey + " option is not valid JSON");
        }
    }

    private static final class TieredExpressionResolution {
        private final boolean configured;
        private final String expression;

        private TieredExpressionResolution(boolean configured, String expression) {
            this.configured = configured;
            this.expression = expression;
        }

        private boolean configured() { return configured; }
        private String expression() { return expression; }
    }

    private BigDecimal resolveGeminiInputAudioPrice(String modelName) {
        String normalizedModel = normalizeRequired(modelName, "Billing model name is required");
        if (normalizedModel.startsWith("gemini-2.5-flash-preview-native-audio")) {
            return new BigDecimal("3.00");
        }
        if (normalizedModel.startsWith("gemini-2.5-flash-preview-lite")) {
            return new BigDecimal("0.50");
        }
        if (normalizedModel.startsWith("gemini-2.5-flash-preview")) {
            return new BigDecimal("1.00");
        }
        if (normalizedModel.startsWith("gemini-2.5-flash")) {
            return new BigDecimal("1.00");
        }
        if (normalizedModel.startsWith("gemini-2.0-flash")) {
            return new BigDecimal("0.70");
        }
        if (normalizedModel.startsWith("gemini-robotics-er-1.5")) {
            return new BigDecimal("1.00");
        }
        return BigDecimal.ZERO;
    }

    private Map<String, BigDecimal> readRatioMap(String ratioJson, String optionKey) {
        try {
            return objectMapper.readValue(ratioJson, new TypeReference<LinkedHashMap<String, BigDecimal>>() {
            });
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, optionKey + " option is invalid");
        }
    }

    private String normalizeRequired(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, message);
        }
        return value.trim();
    }
}
