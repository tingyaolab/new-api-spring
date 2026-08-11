package com.tingyao.ai.newapi.domain.systemsetting;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.ratelimit.parser.ModelRequestRateLimitGroupParser;
import com.tingyao.ai.newapi.domain.console.validation.ConsoleSettingsContentValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.AuthenticationOptionUpdateValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.RatioOptionUpdateValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.ModelRequestRateLimitGroupOptionUpdateValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.StatusCodeRangeOptionUpdateValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.ConsoleSettingsOptionUpdateValidator;
import com.tingyao.ai.newapi.domain.systemsetting.validation.ThemeOptionUpdateValidator;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.PaymentComplianceView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
public class SystemSettingCommandService {

    private static final String PAYMENT_COMPLIANCE_PREFIX = "payment_setting.compliance_";
    private static final String PAYMENT_COMPLIANCE_TERMS_VERSION = "v1";

    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final DefaultModelRatioProvider defaultModelRatioProvider;
    private final ThemeOptionUpdateValidator themeOptionUpdateValidator;
    private final AuthenticationOptionUpdateValidator authenticationOptionUpdateValidator;
    private final RatioOptionUpdateValidator ratioOptionUpdateValidator;
    private final ModelRequestRateLimitGroupOptionUpdateValidator modelRequestRateLimitGroupOptionUpdateValidator;
    private final StatusCodeRangeOptionUpdateValidator statusCodeRangeOptionUpdateValidator;
    private final ConsoleSettingsOptionUpdateValidator consoleSettingsOptionUpdateValidator;

    public SystemSettingCommandService(OptionService optionService,
                                       ObjectMapper objectMapper,
                                       DefaultModelRatioProvider defaultModelRatioProvider) {
        this(optionService, objectMapper, defaultModelRatioProvider,
                new ThemeOptionUpdateValidator(), new AuthenticationOptionUpdateValidator(optionService),
                new RatioOptionUpdateValidator(objectMapper),
                new ModelRequestRateLimitGroupOptionUpdateValidator(
                        new ModelRequestRateLimitGroupParser(objectMapper)
                ), new StatusCodeRangeOptionUpdateValidator(),
                new ConsoleSettingsOptionUpdateValidator(new ConsoleSettingsContentValidator(objectMapper)));
    }

    public SystemSettingCommandService(OptionService optionService,
                                       ObjectMapper objectMapper,
                                       DefaultModelRatioProvider defaultModelRatioProvider,
                                       ThemeOptionUpdateValidator themeOptionUpdateValidator) {
        this(optionService, objectMapper, defaultModelRatioProvider,
                themeOptionUpdateValidator, new AuthenticationOptionUpdateValidator(optionService),
                new RatioOptionUpdateValidator(objectMapper),
                new ModelRequestRateLimitGroupOptionUpdateValidator(
                        new ModelRequestRateLimitGroupParser(objectMapper)
                ), new StatusCodeRangeOptionUpdateValidator(),
                new ConsoleSettingsOptionUpdateValidator(new ConsoleSettingsContentValidator(objectMapper)));
    }

    @Autowired
    public SystemSettingCommandService(OptionService optionService,
                                       ObjectMapper objectMapper,
                                       DefaultModelRatioProvider defaultModelRatioProvider,
                                       ThemeOptionUpdateValidator themeOptionUpdateValidator,
                                       AuthenticationOptionUpdateValidator authenticationOptionUpdateValidator,
                                       RatioOptionUpdateValidator ratioOptionUpdateValidator,
                                       ModelRequestRateLimitGroupOptionUpdateValidator modelRequestRateLimitGroupOptionUpdateValidator,
                                       StatusCodeRangeOptionUpdateValidator statusCodeRangeOptionUpdateValidator,
                                       ConsoleSettingsOptionUpdateValidator consoleSettingsOptionUpdateValidator) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.defaultModelRatioProvider = defaultModelRatioProvider;
        this.themeOptionUpdateValidator = themeOptionUpdateValidator;
        this.authenticationOptionUpdateValidator = authenticationOptionUpdateValidator;
        this.ratioOptionUpdateValidator = ratioOptionUpdateValidator;
        this.modelRequestRateLimitGroupOptionUpdateValidator = modelRequestRateLimitGroupOptionUpdateValidator;
        this.statusCodeRangeOptionUpdateValidator = statusCodeRangeOptionUpdateValidator;
        this.consoleSettingsOptionUpdateValidator = consoleSettingsOptionUpdateValidator;
    }

    public OptionUpdateResult updateOption(String key, JsonNode valueNode) {
        if (key == null || key.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Option key must not be blank");
        }
        if (valueNode == null || valueNode.isNull()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Option value must not be null");
        }

        String normalizedKey = key.trim();
        String normalizedValue = stringifyValue(valueNode);
        validateGenericUpdate(normalizedKey, normalizedValue);
        if (themeOptionUpdateValidator.supports(normalizedKey)
                && !themeOptionUpdateValidator.isValid(normalizedValue)) {
            return OptionUpdateResult.rejectedKey(I18nMessageKeys.OPTION_THEME_INVALID);
        }
        Optional<OptionUpdateResult> authenticationValidationResult =
                authenticationOptionUpdateValidator.validate(normalizedKey, normalizedValue);
        if (authenticationValidationResult.isPresent()) {
            return authenticationValidationResult.get();
        }
        Optional<OptionUpdateResult> ratioValidationResult =
                ratioOptionUpdateValidator.validate(normalizedKey, normalizedValue);
        if (ratioValidationResult.isPresent()) {
            return ratioValidationResult.get();
        }
        Optional<OptionUpdateResult> modelRequestRateLimitGroupValidationResult =
                modelRequestRateLimitGroupOptionUpdateValidator.validate(normalizedKey, normalizedValue);
        if (modelRequestRateLimitGroupValidationResult.isPresent()) {
            return modelRequestRateLimitGroupValidationResult.get();
        }
        Optional<OptionUpdateResult> statusCodeRangeValidationResult =
                statusCodeRangeOptionUpdateValidator.validate(normalizedKey, normalizedValue);
        if (statusCodeRangeValidationResult.isPresent()) {
            return statusCodeRangeValidationResult.get();
        }
        Optional<OptionUpdateResult> consoleSettingsValidationResult =
                consoleSettingsOptionUpdateValidator.validate(normalizedKey, normalizedValue);
        if (consoleSettingsValidationResult.isPresent()) {
            return consoleSettingsValidationResult.get();
        }
        optionService.updateValue(normalizedKey, normalizedValue);
        return OptionUpdateResult.accepted();
    }

    public void refreshOptions() {
        optionService.refresh();
    }

    public PaymentComplianceView confirmPaymentCompliance(AuthContext authContext, boolean confirmed, String clientIp) {
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        if (authContext.isUseAccessToken()) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "This operation requires dashboard session authentication. API access token is not allowed.");
        }
        if (!confirmed) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Please confirm payment compliance");
        }

        long confirmedAt = Instant.now().getEpochSecond();
        String normalizedClientIp = normalizeClientIp(clientIp);

        optionService.updateValue("payment_setting.compliance_confirmed", "true");
        optionService.updateValue("payment_setting.compliance_terms_version", PAYMENT_COMPLIANCE_TERMS_VERSION);
        optionService.updateValue("payment_setting.compliance_confirmed_at", String.valueOf(confirmedAt));
        optionService.updateValue("payment_setting.compliance_confirmed_by", String.valueOf(authContext.getUserId()));
        optionService.updateValue("payment_setting.compliance_confirmed_ip", normalizedClientIp);

        return new PaymentComplianceView(
                true,
                PAYMENT_COMPLIANCE_TERMS_VERSION,
                confirmedAt,
                authContext.getUserId()
        );
    }

    public void resetModelRatio() {
        optionService.updateValue("ModelRatio", defaultModelRatioProvider.getDefaultModelRatioJson());
    }

    private String stringifyValue(JsonNode valueNode) {
        if (valueNode.isTextual()) {
            return valueNode.textValue();
        }
        if (valueNode.isNumber() || valueNode.isBoolean()) {
            return valueNode.asText();
        }
        try {
            return objectMapper.writeValueAsString(valueNode);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Failed to serialize option value");
        }
    }

    private void validateGenericUpdate(String key, String value) {
        if (key.startsWith(PAYMENT_COMPLIANCE_PREFIX)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Payment compliance fields cannot be updated from generic option endpoint");
        }
        if (requiresPaymentCompliance(key, value) && !isPaymentComplianceConfirmed()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Payment compliance confirmation is required");
        }
    }

    private boolean requiresPaymentCompliance(String key, String value) {
        if (!"QuotaForInviter".equals(key) && !"QuotaForInvitee".equals(key)) {
            return false;
        }
        return isPositiveOptionValue(value);
    }

    private boolean isPositiveOptionValue(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }

        String normalizedValue = value.trim();
        try {
            return Integer.parseInt(normalizedValue) > 0;
        } catch (NumberFormatException ignored) {
            // 继续按浮点数校验
        }

        try {
            return Double.parseDouble(normalizedValue) > 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private boolean isPaymentComplianceConfirmed() {
        return optionService.getValue("payment_setting.compliance_confirmed")
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(false);
    }

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "";
        }
        return clientIp.trim();
    }
}
