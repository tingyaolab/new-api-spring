package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ToolSurchargeService {

    private static final String OPTION_TOOL_PRICE_SETTING = "tool_price_setting";
    private static final String TOOL_WEB_SEARCH_PREVIEW = "web_search_preview";

    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public ToolSurchargeService(OptionService optionService, ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public int calculateWebSearchPreviewSurcharge(String modelName,
                                                  int callCount,
                                                  BigDecimal groupRatio,
                                                  BigDecimal quotaPerUnit) {
        if (callCount <= 0) {
            return 0;
        }
        BigDecimal pricePerThousandCalls = resolveToolPrice(TOOL_WEB_SEARCH_PREVIEW, modelName);
        return new BillingQuotaCalculator().calculateFeeQuota(
                pricePerThousandCalls.multiply(BigDecimal.valueOf(callCount)).divide(BigDecimal.valueOf(1000), 8, java.math.RoundingMode.HALF_UP),
                groupRatio,
                quotaPerUnit
        );
    }

    public BigDecimal resolveToolPrice(String toolName, String modelName) {
        Map<String, BigDecimal> prices = loadPrices();
        BigDecimal prefixPrice = resolvePrefixPrice(prices, toolName, modelName == null ? "" : modelName);
        if (prefixPrice != null) {
            return prefixPrice;
        }
        BigDecimal defaultPrice = prices.get(toolName);
        return defaultPrice == null ? BigDecimal.ZERO : defaultPrice;
    }

    private BigDecimal resolvePrefixPrice(Map<String, BigDecimal> prices, String toolName, String modelName) {
        BigDecimal matchedPrice = null;
        int matchedPrefixLength = -1;
        String prefixKey = toolName + ":";
        for (Map.Entry<String, BigDecimal> entry : prices.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(prefixKey) || !key.endsWith("*")) {
                continue;
            }
            String prefix = key.substring(prefixKey.length(), key.length() - 1);
            if (modelName.startsWith(prefix) && prefix.length() > matchedPrefixLength) {
                matchedPrefixLength = prefix.length();
                matchedPrice = entry.getValue();
            }
        }
        return matchedPrice;
    }

    private Map<String, BigDecimal> loadPrices() {
        Map<String, BigDecimal> prices = defaultPrices();
        String rawValue = optionService.getValue(OPTION_TOOL_PRICE_SETTING).orElse(null);
        if (rawValue == null || rawValue.isBlank()) {
            return prices;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(rawValue);
            JsonNode pricesNode = rootNode.has("prices") ? rootNode.get("prices") : rootNode;
            Map<String, BigDecimal> configuredPrices = objectMapper.convertValue(
                    pricesNode,
                    new TypeReference<LinkedHashMap<String, BigDecimal>>() {
                    }
            );
            prices.putAll(configuredPrices);
        } catch (Exception ignored) {
            return prices;
        }
        return prices;
    }

    private Map<String, BigDecimal> defaultPrices() {
        Map<String, BigDecimal> prices = new LinkedHashMap<>();
        prices.put("web_search", new BigDecimal("10.0"));
        prices.put("web_search_preview", new BigDecimal("10.0"));
        prices.put("file_search", new BigDecimal("2.5"));
        prices.put("google_search", new BigDecimal("14.0"));
        prices.put("web_search_preview:gpt-4o*", new BigDecimal("25.0"));
        prices.put("web_search_preview:gpt-4.1*", new BigDecimal("25.0"));
        prices.put("web_search_preview:gpt-4o-mini*", new BigDecimal("25.0"));
        prices.put("web_search_preview:gpt-4.1-mini*", new BigDecimal("25.0"));
        return prices;
    }
}
