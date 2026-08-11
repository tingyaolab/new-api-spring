package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.topup.MockPaymentSessionService;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockPaymentSession;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionPaymentServiceTest {

    @Test
    void createMockOrderUsesExplicitMockProviderAndPendingStatus() {
        PaymentComplianceService complianceService = mock(PaymentComplianceService.class);
        MockTopupSettingsService settingsService = mock(MockTopupSettingsService.class);
        MockPaymentSessionService sessionService = mock(MockPaymentSessionService.class);
        SubscriptionPlanRepository planRepository = mock(SubscriptionPlanRepository.class);
        SubscriptionOrderRepository orderRepository = mock(SubscriptionOrderRepository.class);
        UserSubscriptionRepository subscriptionRepository = mock(UserSubscriptionRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        TopupRepository topupRepository = mock(TopupRepository.class);
        SubscriptionActivationService activationService = mock(SubscriptionActivationService.class);
        SubscriptionPurchaseTransactionService transactionService = mock(SubscriptionPurchaseTransactionService.class);
        SubscriptionPurchaseLogService logService = mock(SubscriptionPurchaseLogService.class);
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC);
        SubscriptionPaymentService paymentService = new SubscriptionPaymentService(
                complianceService, settingsService, sessionService, planRepository, orderRepository,
                subscriptionRepository, userRepository, topupRepository, activationService,
                transactionService, logService, clock);

        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setEnabled(true);
        plan.setPriceAmount(new BigDecimal("9.99"));
        UserEntity user = new UserEntity();
        user.setId(1);
        when(planRepository.isPersistenceAvailable()).thenReturn(true);
        when(orderRepository.isPersistenceAvailable()).thenReturn(true);
        when(subscriptionRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(sessionService.createSubscriptionSession(1))
                .thenReturn(new MockPaymentSession("MOCK-SUB-1-trade", "mock_sub_session"));

        var result = paymentService.createMockOrder(1, 2);

        assertThat(result.getStatus()).isEqualTo("pending");
        assertThat(result.getMockSessionId()).isEqualTo("mock_sub_session");
        verify(activationService).validatePurchaseLimit(1, plan);
        ArgumentCaptor<SubscriptionOrderEntity> orderCaptor = ArgumentCaptor.forClass(SubscriptionOrderEntity.class);
        verify(orderRepository).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getPaymentMethod()).isEqualTo("mock");
        assertThat(orderCaptor.getValue().getPaymentProvider()).isEqualTo("mock");
        assertThat(orderCaptor.getValue().getProviderPayload()).isEqualTo("mock_session_id=mock_sub_session");
    }
}
