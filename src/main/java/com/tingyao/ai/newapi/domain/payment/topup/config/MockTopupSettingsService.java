package com.tingyao.ai.newapi.domain.payment.topup.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class MockTopupSettingsService {

    private static final String OPTION_ENABLED = "payment_setting.mock_enabled";
    private static final String OPTION_MIN_TOPUP = "payment_setting.mock_min_topup";
    private static final String OPTION_UNIT_PRICE = "payment_setting.mock_unit_price";
    private static final String OPTION_GROUP_RATIO = "payment_setting.mock_group_ratio";
    private static final String OPTION_AMOUNT_DISCOUNT = "payment_setting.mock_amount_discount";

    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public MockTopupSettingsService(OptionService optionService, ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public void requireEnabled() {
        if (!isEnabled()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Mock payment is not enabled");
        }
    }

    public boolean isEnabled() {
        return optionService.getValue(OPTION_ENABLED)
                .map(String::trim)
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(false);
    }

    public long getMinTopup() {
        String value = optionService.getValue(OPTION_MIN_TOPUP).orElse("1");
        try {
            long minTopup = Long.parseLong(value.trim());
            if (minTopup <= 0) {
                throw invalidOption(OPTION_MIN_TOPUP);
            }
            return minTopup;
        } catch (NumberFormatException exception) {
            throw invalidOption(OPTION_MIN_TOPUP);
        }
    }

    public BigDecimal getUnitPrice() {
        String value = optionService.getValue(OPTION_UNIT_PRICE).orElse("1.00");
        try {
            BigDecimal unitPrice = new BigDecimal(value.trim());
            if (unitPrice.signum() <= 0) {
                throw invalidOption(OPTION_UNIT_PRICE);
            }
            return unitPrice;
        } catch (NumberFormatException exception) {
            throw invalidOption(OPTION_UNIT_PRICE);
        }
    }

    public BigDecimal getGroupRatio(String group) {
        // 缺少分组配置时回退 default，避免将充值金额计算为零。
        Map<String, BigDecimal> ratios = readDecimalMap(OPTION_GROUP_RATIO, "{\"default\":1}");
        String normalizedGroup = group == null || group.isBlank() ? "default" : group.trim();
        return ratios.getOrDefault(normalizedGroup, ratios.getOrDefault("default", BigDecimal.ONE));
    }

    public BigDecimal getDiscount(long requestedAmount) {
        Map<String, BigDecimal> discounts = readDecimalMap(OPTION_AMOUNT_DISCOUNT, "{}");
        BigDecimal discount = discounts.get(String.valueOf(requestedAmount));
        return discount == null || discount.signum() <= 0 ? BigDecimal.ONE : discount;
    }

    /**
     * 将配置中的优惠档位转换为前端可直接展示的金额映射。
     * 保留配置顺序，使预设金额的显示顺序可控。
     */
    public Map<Long, BigDecimal> getConfiguredDiscounts() {
        Map<String, BigDecimal> configuredDiscounts = readDecimalMap(OPTION_AMOUNT_DISCOUNT, "{}");
        Map<Long, BigDecimal> discounts = new LinkedHashMap<>();
        for (Map.Entry<String, BigDecimal> entry : configuredDiscounts.entrySet()) {
            long amount = parseDiscountAmount(entry.getKey());
            BigDecimal discount = entry.getValue();
            if (discount != null && discount.signum() > 0) {
                discounts.put(amount, discount);
            }
        }
        return discounts;
    }

    private Map<String, BigDecimal> readDecimalMap(String optionKey, String defaultValue) {
        String value = optionService.getValue(optionKey).orElse(defaultValue);
        try {
            Map<String, BigDecimal> values = objectMapper.readValue(value,
                    new TypeReference<LinkedHashMap<String, BigDecimal>>() {
                    });
            return values == null ? Map.of() : values;
        } catch (Exception exception) {
            // 支付金额配置不可静默降级，避免管理员误配后继续收款。
            throw invalidOption(optionKey);
        }
    }

    private long parseDiscountAmount(String value) {
        // 非正数档位无法作为钱包预设金额，按配置错误处理。
        try {
            long amount = Long.parseLong(value);
            if (amount <= 0) {
                throw invalidOption(OPTION_AMOUNT_DISCOUNT);
            }
            return amount;
        } catch (NumberFormatException exception) {
            throw invalidOption(OPTION_AMOUNT_DISCOUNT);
        }
    }

    private BusinessException invalidOption(String optionKey) {
        return new BusinessException(ErrorCode.SYSTEM_ERROR, optionKey + " option is invalid");
    }
}
