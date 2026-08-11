package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionPurchaseTransactionServiceTest {

    private SubscriptionOrderRepository orderRepository;
    private SubscriptionPlanRepository planRepository;
    private UserRepository userRepository;
    private TopupRepository topupRepository;
    private SubscriptionActivationService activationService;
    private SubscriptionBalanceQuotaCalculator quotaCalculator;
    private SubscriptionPurchaseTransactionService transactionService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(SubscriptionOrderRepository.class);
        planRepository = mock(SubscriptionPlanRepository.class);
        userRepository = mock(UserRepository.class);
        topupRepository = mock(TopupRepository.class);
        activationService = mock(SubscriptionActivationService.class);
        quotaCalculator = mock(SubscriptionBalanceQuotaCalculator.class);
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC);
        transactionService = new SubscriptionPurchaseTransactionService(
                orderRepository, planRepository, userRepository, topupRepository,
                activationService, quotaCalculator, clock);
    }

    @Test
    void completePendingMockOrderAllowsDisabledPlanAndCreatesTopupMirror() {
        SubscriptionOrderEntity order = order("pending", "mock");
        SubscriptionPlanEntity plan = plan(false);
        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setId(8);
        when(orderRepository.findByTradeNoForUpdate("trade-1")).thenReturn(Optional.of(order));
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));
        when(activationService.activate(1, plan, "order")).thenReturn(subscription);
        when(topupRepository.findByTradeNo("trade-1")).thenReturn(Optional.empty());

        var result = transactionService.completeMockOrder("trade-1", 99);

        assertThat(result.isAlreadyCompleted()).isFalse();
        assertThat(result.getUserSubscriptionId()).isEqualTo(8);
        assertThat(order.getStatus()).isEqualTo("success");
        assertThat(order.getProviderPayload()).contains("completed_by=99");
        verify(orderRepository).update(order);
        ArgumentCaptor<TopupEntity> topupCaptor = ArgumentCaptor.forClass(TopupEntity.class);
        verify(topupRepository).insert(topupCaptor.capture());
        assertThat(topupCaptor.getValue().getAmount()).isZero();
        assertThat(topupCaptor.getValue().getMockSessionId()).isNull();
    }

    @Test
    void completeSuccessfulOrderIsIdempotent() {
        SubscriptionOrderEntity order = order("success", "mock");
        when(orderRepository.findByTradeNoForUpdate("trade-1")).thenReturn(Optional.of(order));

        var result = transactionService.completeMockOrder("trade-1", 99);

        assertThat(result.isAlreadyCompleted()).isTrue();
        verify(activationService, never()).activate(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void completeEpayOrderKeepsRowLockBoundaryAndStoresSanitizedPayload() {
        SubscriptionOrderEntity order = order("pending", "epay");
        order.setPaymentMethod("wxpay");
        SubscriptionPlanEntity plan = plan(false);
        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setId(9);
        when(orderRepository.findByTradeNoForUpdate("trade-1")).thenReturn(Optional.of(order));
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));
        when(activationService.activate(1, plan, "order")).thenReturn(subscription);
        when(topupRepository.findByTradeNo("trade-1")).thenReturn(Optional.empty());

        var result = transactionService.completeEpayOrder(
                "trade-1", "{\"trade_no\":\"gateway-1\"}", "alipay");

        assertThat(result.isAlreadyCompleted()).isFalse();
        assertThat(result.getPaymentMethod()).isEqualTo("alipay");
        assertThat(order.getProviderPayload()).isEqualTo("{\"trade_no\":\"gateway-1\"}");
        assertThat(order.getStatus()).isEqualTo("success");
        verify(orderRepository).update(order);
        verify(activationService).activate(1, plan, "order");
    }

    @Test
    void balancePurchaseDeductsQuotaWithoutChangingUsedQuotaAndCreatesSuccessOrder() {
        SubscriptionPlanEntity plan = plan(true);
        UserEntity user = new UserEntity();
        user.setId(1);
        user.setQuota(600);
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));
        when(quotaCalculator.calculate(new BigDecimal("1.00"))).thenReturn(500L);
        when(userRepository.findByIdForUpdate(1)).thenReturn(Optional.of(user));
        when(userRepository.decreaseQuota(1, 500)).thenReturn(true);

        var result = transactionService.purchaseWithBalance(1, 2);

        assertThat(result.getChargedQuota()).isEqualTo(500);
        verify(userRepository).decreaseQuota(1, 500);
        verify(activationService).activate(1, plan, "balance");
        ArgumentCaptor<SubscriptionOrderEntity> orderCaptor = ArgumentCaptor.forClass(SubscriptionOrderEntity.class);
        verify(orderRepository).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getStatus()).isEqualTo("success");
        assertThat(orderCaptor.getValue().getPaymentProvider()).isEqualTo("balance");
        assertThat(orderCaptor.getValue().getProviderPayload()).isEqualTo("charged_quota=500");
    }

    private SubscriptionOrderEntity order(String status, String provider) {
        SubscriptionOrderEntity order = new SubscriptionOrderEntity();
        order.setId(4);
        order.setUserId(1);
        order.setPlanId(2);
        order.setMoney(1.0D);
        order.setTradeNo("trade-1");
        order.setPaymentMethod("mock");
        order.setPaymentProvider(provider);
        order.setProviderPayload("mock_session_id=session-1");
        order.setStatus(status);
        order.setCreateTime(900L);
        return order;
    }

    private SubscriptionPlanEntity plan(boolean enabled) {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setTitle("Pro");
        plan.setPriceAmount(new BigDecimal("1.00"));
        plan.setEnabled(enabled);
        plan.setAllowBalancePay(true);
        plan.setAllowWalletOverflow(true);
        return plan;
    }
}
