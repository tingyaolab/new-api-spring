package com.tingyao.ai.newapi.domain.payment.compliance;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

@Service
public class PaymentComplianceService {

    private static final String OPTION_COMPLIANCE_CONFIRMED = "payment_setting.compliance_confirmed";
    private static final String OPTION_COMPLIANCE_TERMS_VERSION = "payment_setting.compliance_terms_version";

    private final OptionService optionService;

    public PaymentComplianceService(OptionService optionService) {
        this.optionService = optionService;
    }

    public void requireConfirmed() {
        if (!isConfirmed()) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.PAYMENT_COMPLIANCE_REQUIRED);
        }
    }

    public boolean isConfirmed() {
        return optionService.getValue(OPTION_COMPLIANCE_CONFIRMED)
                .map(String::trim)
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(false);
    }

    /**
     * 返回前端展示的已确认条款版本。
     * 钱包据此提示当前的支付合规状态。
     */
    public String getTermsVersion() {
        return optionService.getValue(OPTION_COMPLIANCE_TERMS_VERSION)
                .map(String::trim)
                .orElse("");
    }
}
