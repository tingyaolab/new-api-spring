package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentMethod;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupInfo;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupPaymentMethod;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 组装钱包前端所需的普通充值配置。 */
@Service
public class MockTopupInfoService {

    private final PaymentComplianceService paymentComplianceService;
    private final MockTopupSettingsService mockTopupSettingsService;
    private final TopupPricingService topupPricingService;
    private final EpayTopupService epayTopupService;

    public MockTopupInfoService(PaymentComplianceService paymentComplianceService,
                                MockTopupSettingsService mockTopupSettingsService,
                                TopupPricingService topupPricingService,
                                EpayTopupService epayTopupService) {
        this.paymentComplianceService = paymentComplianceService;
        this.mockTopupSettingsService = mockTopupSettingsService;
        this.topupPricingService = topupPricingService;
        this.epayTopupService = epayTopupService;
    }

    /**
     * 生成 Go 钱包前端所需的完整开关集合。
     * 真实网关配置完整时优先暴露 Epay，否则回退到独立 Mock 能力。
     */
    public MockTopupInfo getInfo() {
        boolean complianceConfirmed = paymentComplianceService.isConfirmed();
        java.util.Optional<EpaySettings> epaySettings = epayTopupService.findOnlineTopupSettings();
        if (epaySettings.isPresent()) {
            return buildEpayInfo(epaySettings.get(), complianceConfirmed);
        }
        boolean mockPaymentEnabled = complianceConfirmed && mockTopupSettingsService.isEnabled();
        long minimumAmount = topupPricingService.getMinimumRequestedAmount();
        Map<Long, BigDecimal> discounts = mockTopupSettingsService.getConfiguredDiscounts();
        List<MockTopupPaymentMethod> paymentMethods = buildPaymentMethods(mockPaymentEnabled, minimumAmount);

        return new MockTopupInfo(
                mockPaymentEnabled,
                false,
                paymentMethods,
                minimumAmount,
                minimumAmount,
                new ArrayList<>(discounts.keySet()),
                discounts,
                false,
                false,
                false,
                complianceConfirmed,
                complianceConfirmed,
                paymentComplianceService.getTermsVersion()
        );
    }

    private MockTopupInfo buildEpayInfo(EpaySettings settings, boolean complianceConfirmed) {
        long minimumAmount = topupPricingService.getMinimumRequestedAmount(settings.getMinTopup());
        List<MockTopupPaymentMethod> paymentMethods = new ArrayList<>();
        for (EpayPaymentMethod method : settings.getPaymentMethods()) {
            long methodMinimum = method.getMinTopup() == null
                    ? minimumAmount
                    : topupPricingService.getMinimumRequestedAmount(method.getMinTopup());
            paymentMethods.add(new MockTopupPaymentMethod(
                    method.getName(), method.getIcon(), method.getType(), method.getColor(), methodMinimum));
        }
        return new MockTopupInfo(
                true,
                false,
                paymentMethods,
                minimumAmount,
                minimumAmount,
                settings.getAmountOptions(),
                settings.getAmountDiscounts(),
                false,
                false,
                false,
                complianceConfirmed,
                complianceConfirmed,
                paymentComplianceService.getTermsVersion()
        );
    }

    private List<MockTopupPaymentMethod> buildPaymentMethods(boolean mockPaymentEnabled, long minimumAmount) {
        if (!mockPaymentEnabled) {
            return List.of();
        }
        // 使用普通支付类型，使 Go 前端复用既有表单跳转流程。
        return List.of(new MockTopupPaymentMethod(
                "Mock Payment", MockPaymentSessionService.PAYMENT_METHOD, minimumAmount));
    }
}
