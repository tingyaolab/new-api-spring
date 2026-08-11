package com.tingyao.ai.newapi.domain.subscription.plan;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionPlanManagementServiceTest {

    private SubscriptionPlanRepository subscriptionPlanRepository;
    private BillingRatioService billingRatioService;
    private SubscriptionPlanManagementService managementService;

    @BeforeEach
    void setUp() {
        PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
        billingRatioService = mock(BillingRatioService.class);
        subscriptionPlanRepository = mock(SubscriptionPlanRepository.class);
        when(subscriptionPlanRepository.isPersistenceAvailable()).thenReturn(true);
        when(billingRatioService.listConfiguredGroups()).thenReturn(List.of("default", "vip"));
        managementService = new SubscriptionPlanManagementService(
                paymentComplianceService, billingRatioService, subscriptionPlanRepository);
    }

    @Test
    void createUsesGoDefaultsAndDefersCustomDurationValidation() {
        SubscriptionPlanEntity plan = basePlan();
        plan.setDurationUnit("custom");
        plan.setDurationValue(0);
        plan.setCustomSeconds(0L);
        plan.setEnabled(false);
        plan.setAllowBalancePay(null);
        plan.setAllowWalletOverflow(null);

        SubscriptionPlanEntity created = managementService.create(plan);

        assertThat(created.getEnabled()).isTrue();
        assertThat(created.getAllowBalancePay()).isTrue();
        assertThat(created.getAllowWalletOverflow()).isTrue();
        assertThat(created.getCustomSeconds()).isZero();
        assertThat(created.getCurrency()).isEqualTo("USD");
        verify(subscriptionPlanRepository).insert(created);
    }

    @Test
    void updateOmitsNullableBooleanFieldsAndAllowsMissingTarget() {
        SubscriptionPlanEntity plan = basePlan();
        plan.setAllowBalancePay(null);
        plan.setAllowWalletOverflow(false);

        managementService.update(99, plan);

        verify(subscriptionPlanRepository).updatePlan(plan, false, true);
        assertThat(plan.getId()).isEqualTo(99);
    }

    @Test
    void createRejectsGroupOutsideGroupRatioConfiguration() {
        SubscriptionPlanEntity plan = basePlan();
        plan.setUpgradeGroup("missing");

        assertThatThrownBy(() -> managementService.create(plan))
                .isInstanceOf(BusinessException.class)
                .hasMessage("升级分组不存在");
    }

    private SubscriptionPlanEntity basePlan() {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setTitle(" Pro ");
        plan.setSubtitle("");
        plan.setPriceAmount(new BigDecimal("9.99"));
        plan.setCurrency("CNY");
        plan.setDurationUnit("month");
        plan.setDurationValue(1);
        plan.setCustomSeconds(0L);
        plan.setEnabled(true);
        plan.setSortOrder(0);
        plan.setAllowBalancePay(true);
        plan.setAllowWalletOverflow(true);
        plan.setStripePriceId("");
        plan.setCreemProductId("");
        plan.setWaffoPancakeProductId("");
        plan.setMaxPurchasePerUser(0);
        plan.setUpgradeGroup("");
        plan.setDowngradeGroup("");
        plan.setTotalAmount(0L);
        plan.setQuotaResetPeriod("never");
        plan.setQuotaResetCustomSeconds(0L);
        return plan;
    }
}
