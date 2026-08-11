package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockPaymentSession;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupCheckout;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupOrderResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupCompletionResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TopupOrderServiceTest {

    private PaymentComplianceService paymentComplianceService;
    private MockTopupSettingsService mockTopupSettingsService;
    private TopupPricingService topupPricingService;
    private MockPaymentSessionService mockPaymentSessionService;
    private TopupRepository topupRepository;
    private UserRepository userRepository;
    private TopupLogService topupLogService;
    private TopupOrderService topupOrderService;

    @BeforeEach
    void setUp() {
        paymentComplianceService = mock(PaymentComplianceService.class);
        mockTopupSettingsService = mock(MockTopupSettingsService.class);
        topupPricingService = mock(TopupPricingService.class);
        mockPaymentSessionService = mock(MockPaymentSessionService.class);
        topupRepository = mock(TopupRepository.class);
        userRepository = mock(UserRepository.class);
        topupLogService = mock(TopupLogService.class);
        when(topupRepository.isPersistenceAvailable()).thenReturn(true);

        topupOrderService = new TopupOrderService(
                paymentComplianceService,
                mockTopupSettingsService,
                topupPricingService,
                mockPaymentSessionService,
                topupRepository,
                userRepository,
                topupLogService
        );
    }

    @Test
    void createMockOrderPersistsPendingOrderAndReturnsLocalSession() {
        when(topupPricingService.calculate(2L, "default"))
                .thenReturn(new TopupPricing(2L, new BigDecimal("2.00")));
        when(mockPaymentSessionService.createSession(7))
                .thenReturn(new MockPaymentSession("MOCK-7-abc", "mock_abc"));

        MockTopupOrderResult result = topupOrderService.createMockOrder(7, 2L, "default");

        assertThat(result.getTradeNo()).isEqualTo("MOCK-7-abc");
        assertThat(result.getMockSessionId()).isEqualTo("mock_abc");
        ArgumentCaptor<TopupEntity> orderCaptor = ArgumentCaptor.forClass(TopupEntity.class);
        verify(topupRepository).insert(orderCaptor.capture());
        TopupEntity order = orderCaptor.getValue();
        assertThat(order.getAmount()).isEqualTo(2L);
        assertThat(order.getMoney()).isEqualByComparingTo("2.00");
        assertThat(order.getStatus()).isEqualTo(TopupOrderStatus.PENDING.getValue());
        assertThat(order.getPaymentMethod()).isEqualTo(MockPaymentSessionService.PAYMENT_METHOD);
        assertThat(order.getMockSessionId()).isEqualTo("mock_abc");
    }

    @Test
    void completeMockOrderUsesStatusCasThenCreditsQuotaAndWritesTopupLog() {
        TopupEntity order = pendingOrder();
        when(topupRepository.findByTradeNo("MOCK-7-abc")).thenReturn(Optional.of(order));
        when(topupPricingService.calculateCreditQuota(2L)).thenReturn(1_000_000);
        when(topupRepository.markPendingCompleted(any(), anyLong(), any())).thenReturn(true);
        when(userRepository.increaseQuota(7, 1_000_000)).thenReturn(true);

        TopupCompletionResult result = topupOrderService.completeMockOrder("MOCK-7-abc", 1, "127.0.0.1");

        assertThat(result.isAlreadyCompleted()).isFalse();
        assertThat(result.getCreditedQuota()).isEqualTo(1_000_000);
        verify(topupRepository).markPendingCompleted("MOCK-7-abc", order.getCompleteTime(), 1);
        verify(userRepository).increaseQuota(7, 1_000_000);
        verify(topupLogService).recordMockCompletion(order, 1_000_000, "127.0.0.1");
    }

    @Test
    void completeMockOrderReturnsIdempotentResultForSuccessfulOrder() {
        TopupEntity order = pendingOrder();
        order.setStatus(TopupOrderStatus.SUCCESS.getValue());
        when(topupRepository.findByTradeNo("MOCK-7-abc")).thenReturn(Optional.of(order));

        TopupCompletionResult result = topupOrderService.completeMockOrder("MOCK-7-abc", 1, "127.0.0.1");

        assertThat(result.isAlreadyCompleted()).isTrue();
        assertThat(result.getCreditedQuota()).isZero();
        verify(topupRepository, never()).markPendingCompleted(any(), anyLong(), any());
        verify(userRepository, never()).increaseQuota(any(), anyInt());
        verify(topupLogService, never()).recordMockCompletion(any(), anyInt(), any());
    }

    @Test
    void completeEpayOrderUsesProviderScopedCasBeforeCreditingQuota() {
        TopupEntity order = pendingOrder();
        order.setPaymentProvider("epay");
        order.setPaymentMethod("wxpay");
        when(topupRepository.findByTradeNo("USR7NOabc")).thenReturn(Optional.of(order));
        order.setTradeNo("USR7NOabc");
        when(topupPricingService.calculateCreditQuota(2L)).thenReturn(1_000_000);
        when(topupRepository.markPendingEpayCompleted(any(), anyLong(), any())).thenReturn(true);
        when(userRepository.increaseQuota(7, 1_000_000)).thenReturn(true);
        EpayCallbackPayload payload = new EpayCallbackPayload(
                "alipay", "gateway-1", "USR7NOabc", "TUC2", "2.00", "TRADE_SUCCESS");

        TopupCompletionResult result = topupOrderService.completeEpayOrder(payload, "127.0.0.1");

        assertThat(result.isAlreadyCompleted()).isFalse();
        verify(topupRepository).markPendingEpayCompleted("USR7NOabc", order.getCompleteTime(), "alipay");
        verify(userRepository).increaseQuota(7, 1_000_000);
        verify(topupLogService).recordEpayCompletion(order, 1_000_000, "127.0.0.1");
    }

    @Test
    void openMockCheckoutReturnsOnlyTheCurrentUsersMatchingSession() {
        TopupEntity order = pendingOrder();
        order.setMockSessionId("mock_abc");
        order.setMoney(new BigDecimal("2.00"));
        when(topupRepository.findByTradeNo("MOCK-7-abc")).thenReturn(Optional.of(order));

        MockTopupCheckout checkout = topupOrderService.openMockCheckout(7, "MOCK-7-abc", "mock_abc");

        assertThat(checkout.getTradeNo()).isEqualTo("MOCK-7-abc");
        assertThat(checkout.getMoney()).isEqualByComparingTo("2.00");
        assertThat(checkout.getStatus()).isEqualTo(TopupOrderStatus.PENDING.getValue());
    }

    @Test
    void openMockCheckoutRejectsAnotherUsersSession() {
        TopupEntity order = pendingOrder();
        order.setMockSessionId("mock_abc");
        when(topupRepository.findByTradeNo("MOCK-7-abc")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> topupOrderService.openMockCheckout(8, "MOCK-7-abc", "mock_abc"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Mock checkout session is invalid");
    }

    private TopupEntity pendingOrder() {
        TopupEntity order = new TopupEntity();
        order.setUserId(7);
        order.setAmount(2L);
        order.setTradeNo("MOCK-7-abc");
        order.setPaymentProvider(MockPaymentSessionService.PAYMENT_PROVIDER);
        order.setStatus(TopupOrderStatus.PENDING.getValue());
        return order;
    }
}
