package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.log.RelayLogRecordService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class RelayViolationFeeService {

    private static final Logger log = LoggerFactory.getLogger(RelayViolationFeeService.class);

    private static final String CSAM_VIOLATION_MARKER = "Failed check: SAFETY_CHECK_TYPE";
    private static final String USAGE_GUIDELINES_MARKER = "Content violates usage guidelines";
    private static final String OPTION_VIOLATION_DEDUCTION_ENABLED = "ViolationDeductionEnabled";
    private static final String OPTION_VIOLATION_DEDUCTION_AMOUNT = "ViolationDeductionAmount";
    private static final BigDecimal DEFAULT_VIOLATION_DEDUCTION_AMOUNT = new BigDecimal("0.05");

    private final OptionService optionService;
    private final BillingRatioService billingRatioService;
    private final BillingDisplaySettingService billingDisplaySettingService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final BillingSessionService billingSessionService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final RelayLogRecordService relayLogRecordService;

    public RelayViolationFeeService(OptionService optionService,
                                    BillingRatioService billingRatioService,
                                    BillingDisplaySettingService billingDisplaySettingService,
                                    BillingQuotaCalculator billingQuotaCalculator,
                                    BillingSessionService billingSessionService,
                                    RelayUsageAccountingService relayUsageAccountingService,
                                    RelayLogRecordService relayLogRecordService) {
        this.optionService = optionService;
        this.billingRatioService = billingRatioService;
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.billingSessionService = billingSessionService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.relayLogRecordService = relayLogRecordService;
    }

    public void chargeIfNeeded(RelayContext relayContext, BusinessException exception) {
        if (exception == null) {
            return;
        }
        chargeIfNeeded(relayContext, exception.getMessage());
    }

    /** 违规内容必须在重试决策前被标记为不可重试。 */
    public BusinessException normalizeForRetry(BusinessException exception) {
        if (exception == null || exception.isSkipRetry() || !shouldCharge(exception.getMessage())) {
            return exception;
        }
        return new BusinessException(exception.getErrorCode(), exception.getMessage(),
                exception.getResponseStatusCode(), true);
    }

    public void chargeIfNeeded(RelayContext relayContext, RelayHttpResponse relayHttpResponse) {
        if (relayHttpResponse == null) {
            return;
        }
        chargeIfNeeded(relayContext, relayHttpResponse.getBody());
    }

    private void chargeIfNeeded(RelayContext relayContext, String errorText) {
        if (relayContext == null || !shouldCharge(errorText)) {
            return;
        }
        if (!isViolationDeductionEnabled()) {
            return;
        }
        BigDecimal groupRatio = billingRatioService.resolveGroupRatio(relayContext.getEffectiveGroup());
        BigDecimal quotaPerUnit = BigDecimal.valueOf(billingDisplaySettingService.getSettings().getQuotaPerUnit());
        int feeQuota = billingQuotaCalculator.calculateFeeQuota(readViolationAmount(), groupRatio, quotaPerUnit);
        if (feeQuota <= 0) {
            return;
        }
        try {
            billingSessionService.charge(
                    relayContext.getTokenContext().getUserId(),
                    relayContext.getTokenContext().getTokenId(),
                    feeQuota
            );
            relayUsageAccountingService.recordSettledUsage(relayContext, feeQuota);
            relayLogRecordService.recordViolationFee(relayContext, feeQuota, 0L);
            log.warn(
                    "Relay violation fee charged, userId={}, tokenId={}, model={}, channelId={}, quota={}",
                    relayContext.getTokenContext().getUserId(),
                    relayContext.getTokenContext().getTokenId(),
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    feeQuota
            );
        } catch (Exception chargeException) {
            log.error(
                    "Relay violation fee charge failed, userId={}, tokenId={}, model={}, channelId={}",
                    relayContext.getTokenContext().getUserId(),
                    relayContext.getTokenContext().getTokenId(),
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    chargeException
            );
        }
    }

    private boolean shouldCharge(String errorText) {
        return errorText != null
                && (errorText.contains(CSAM_VIOLATION_MARKER) || errorText.contains(USAGE_GUIDELINES_MARKER));
    }

    private boolean isViolationDeductionEnabled() {
        return optionService.getValue(OPTION_VIOLATION_DEDUCTION_ENABLED)
                .map(value -> "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim()))
                .orElse(true);
    }

    private BigDecimal readViolationAmount() {
        return optionService.getValue(OPTION_VIOLATION_DEDUCTION_AMOUNT)
                .map(this::parseAmount)
                .orElse(DEFAULT_VIOLATION_DEDUCTION_AMOUNT);
    }

    private BigDecimal parseAmount(String value) {
        try {
            BigDecimal amount = new BigDecimal(value.trim());
            return amount.signum() < 0 ? BigDecimal.ZERO : amount;
        } catch (Exception exception) {
            return DEFAULT_VIOLATION_DEDUCTION_AMOUNT;
        }
    }
}
