package com.tingyao.ai.newapi.domain.payment.epay.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentMethod;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 从运行时 Option 快照解析易支付配置。 */
@Service
public class EpaySettingsResolver {

    private static final String OPTION_PAY_ADDRESS = "PayAddress";
    private static final String OPTION_CALLBACK_ADDRESS = "CustomCallbackAddress";
    private static final String OPTION_MERCHANT_ID = "EpayId";
    private static final String OPTION_MERCHANT_KEY = "EpayKey";
    private static final String OPTION_PRICE = "Price";
    private static final String OPTION_MIN_TOPUP = "MinTopUp";
    private static final String OPTION_GROUP_RATIO = "TopupGroupRatio";
    private static final String OPTION_PAY_METHODS = "PayMethods";
    private static final String OPTION_AMOUNT_OPTIONS = "payment_setting.amount_options";
    private static final String OPTION_AMOUNT_DISCOUNT = "payment_setting.amount_discount";

    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final PaymentComplianceService paymentComplianceService;

    public EpaySettingsResolver(OptionService optionService,
                                ObjectMapper objectMapper,
                                PaymentComplianceService paymentComplianceService) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.paymentComplianceService = paymentComplianceService;
    }

    /** 钱包下单额外执行已确认的后端合规门控。 */
    public EpaySettings resolveForTopup() {
        paymentComplianceService.requireConfirmed();
        EpaySettings settings = resolveConfigured();
        if (settings.getPaymentMethods().isEmpty()) {
            throw paymentNotConfigured();
        }
        return settings;
    }

    /** 订阅回调按 Go 行为只要求商户配置，不重新检查支付合规。 */
    public EpaySettings resolveConfigured() {
        String payAddress = read(OPTION_PAY_ADDRESS);
        String merchantId = read(OPTION_MERCHANT_ID);
        String merchantKey = read(OPTION_MERCHANT_KEY);
        if (payAddress.isEmpty() || merchantId.isEmpty() || merchantKey.isEmpty()) {
            throw paymentNotConfigured();
        }

        URI gatewayBaseUrl = parseHttpUrl(payAddress);
        long minTopup = parsePositiveLong(OPTION_MIN_TOPUP, "1");
        BigDecimal unitPrice = parsePositiveDecimal(OPTION_PRICE, "7.3");
        Map<String, BigDecimal> groupRatios = parseGroupRatios();
        Map<Long, BigDecimal> amountDiscounts = parseAmountDiscounts();
        List<Long> amountOptions = parseAmountOptions();
        List<EpayPaymentMethod> paymentMethods = parsePaymentMethods();
        String serverAddress = read("ServerAddress");
        String callbackAddress = read(OPTION_CALLBACK_ADDRESS);
        if (callbackAddress.isEmpty()) {
            callbackAddress = serverAddress;
        }

        return new EpaySettings(
                gatewayBaseUrl,
                merchantId,
                merchantKey,
                serverAddress,
                callbackAddress,
                normalizeTheme(read(ThemeOptionKeys.FRONTEND)),
                unitPrice,
                minTopup,
                groupRatios,
                amountDiscounts,
                amountOptions,
                paymentMethods
        );
    }

    /** 状态接口只暴露配置完整且合规确认后的真实支付能力。 */
    public boolean isOnlineTopupEnabled() {
        if (!paymentComplianceService.isConfirmed()) {
            return false;
        }
        try {
            return !resolveConfigured().getPaymentMethods().isEmpty();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public Optional<EpaySettings> findOnlineTopupSettings() {
        if (!isOnlineTopupEnabled()) {
            return Optional.empty();
        }
        return Optional.of(resolveConfigured());
    }

    private List<EpayPaymentMethod> parsePaymentMethods() {
        try {
            List<EpayPaymentMethod> methods = objectMapper.readValue(
                    readOrDefault(OPTION_PAY_METHODS, "[]"),
                    new TypeReference<List<EpayPaymentMethod>>() {
                    });
            if (methods == null) {
                return List.of();
            }
            List<EpayPaymentMethod> normalized = new ArrayList<>();
            Set<String> types = new LinkedHashSet<>();
            for (EpayPaymentMethod method : methods) {
                if (method == null || isBlank(method.getName()) || isBlank(method.getType())) {
                    throw paymentNotConfigured();
                }
                method.setName(method.getName().trim());
                method.setType(method.getType().trim());
                method.setIcon(trim(method.getIcon()));
                method.setColor(trim(method.getColor()));
                if (method.getMinTopup() != null && method.getMinTopup() <= 0) {
                    throw paymentNotConfigured();
                }
                if (!types.add(method.getType())) {
                    throw paymentNotConfigured();
                }
                normalized.add(method);
            }
            return normalized;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw paymentNotConfigured();
        }
    }

    private Map<String, BigDecimal> parseGroupRatios() {
        try {
            Map<String, BigDecimal> ratios = objectMapper.readValue(
                    readOrDefault(OPTION_GROUP_RATIO, "{\"default\":1}"),
                    new TypeReference<LinkedHashMap<String, BigDecimal>>() {
                    });
            return ratios == null ? Map.of() : ratios;
        } catch (Exception exception) {
            throw paymentNotConfigured();
        }
    }

    private Map<Long, BigDecimal> parseAmountDiscounts() {
        try {
            Map<String, BigDecimal> rawDiscounts = objectMapper.readValue(
                    readOrDefault(OPTION_AMOUNT_DISCOUNT, "{}"),
                    new TypeReference<LinkedHashMap<String, BigDecimal>>() {
                    });
            Map<Long, BigDecimal> discounts = new LinkedHashMap<>();
            if (rawDiscounts == null) {
                return discounts;
            }
            for (Map.Entry<String, BigDecimal> entry : rawDiscounts.entrySet()) {
                long amount = Long.parseLong(entry.getKey());
                if (amount <= 0 || entry.getValue() == null || entry.getValue().signum() <= 0) {
                    throw paymentNotConfigured();
                }
                discounts.put(amount, entry.getValue());
            }
            return discounts;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw paymentNotConfigured();
        }
    }

    private List<Long> parseAmountOptions() {
        try {
            List<Long> options = objectMapper.readValue(
                    readOrDefault(OPTION_AMOUNT_OPTIONS, "[]"),
                    new TypeReference<List<Long>>() {
                    });
            if (options == null) {
                return List.of();
            }
            for (Long option : options) {
                if (option == null || option <= 0) {
                    throw paymentNotConfigured();
                }
            }
            return options;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw paymentNotConfigured();
        }
    }

    private URI parseHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            if ((scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null) {
                throw paymentNotConfigured();
            }
            return uri;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw paymentNotConfigured();
        }
    }

    private long parsePositiveLong(String key, String defaultValue) {
        try {
            long value = Long.parseLong(readOrDefault(key, defaultValue));
            if (value <= 0) {
                throw paymentNotConfigured();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw paymentNotConfigured();
        }
    }

    private BigDecimal parsePositiveDecimal(String key, String defaultValue) {
        try {
            BigDecimal value = new BigDecimal(readOrDefault(key, defaultValue));
            if (value.signum() <= 0) {
                throw paymentNotConfigured();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw paymentNotConfigured();
        }
    }

    private String read(String key) {
        return optionService.getValue(key).map(String::trim).orElse("");
    }

    private String readOrDefault(String key, String defaultValue) {
        String value = read(key);
        return value.isEmpty() ? defaultValue : value;
    }

    private String normalizeTheme(String theme) {
        String normalized = trim(theme);
        if (normalized.length() >= 2 && normalized.startsWith("\"") && normalized.endsWith("\"")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return ThemeOptionKeys.DEFAULT_THEME.equals(normalized)
                ? ThemeOptionKeys.DEFAULT_THEME
                : ThemeOptionKeys.CLASSIC_THEME;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private I18nBusinessException paymentNotConfigured() {
        return new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.PAYMENT_NOT_CONFIGURED);
    }
}
