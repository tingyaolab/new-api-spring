package com.tingyao.ai.newapi.domain.subscription.payment.epay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.EpayPaymentUrlBuilder;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTradeNumberGenerator;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettingsResolver;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentMethod;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPurchaseRequest;
import com.tingyao.ai.newapi.domain.payment.epay.protocol.EpayProtocolClient;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionActivationService;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPurchaseLogService;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPurchaseTransactionService;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EpaySubscriptionServiceTest {

    private EpaySettingsResolver settingsResolver;
    private EpayProtocolClient protocolClient;
    private EpayPaymentUrlBuilder paymentUrlBuilder;
    private EpayTradeNumberGenerator tradeNumberGenerator;
    private SubscriptionPlanRepository planRepository;
    private SubscriptionOrderRepository orderRepository;
    private UserRepository userRepository;
    private SubscriptionActivationService activationService;
    private SubscriptionPurchaseTransactionService transactionService;
    private SubscriptionPurchaseLogService purchaseLogService;
    private EpaySubscriptionService service;

    @BeforeEach
    void setUp() {
        settingsResolver = mock(EpaySettingsResolver.class);
        protocolClient = mock(EpayProtocolClient.class);
        paymentUrlBuilder = mock(EpayPaymentUrlBuilder.class);
        tradeNumberGenerator = mock(EpayTradeNumberGenerator.class);
        planRepository = mock(SubscriptionPlanRepository.class);
        orderRepository = mock(SubscriptionOrderRepository.class);
        userRepository = mock(UserRepository.class);
        activationService = mock(SubscriptionActivationService.class);
        transactionService = mock(SubscriptionPurchaseTransactionService.class);
        purchaseLogService = mock(SubscriptionPurchaseLogService.class);
        when(planRepository.isPersistenceAvailable()).thenReturn(true);
        when(orderRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        service = new EpaySubscriptionService(
                mock(PaymentComplianceService.class), settingsResolver, protocolClient,
                paymentUrlBuilder, tradeNumberGenerator, planRepository, orderRepository,
                userRepository, activationService, transactionService, purchaseLogService,
                new ObjectMapper(), Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    @Test
    void createsPendingOrderBeforeReturningSignedForm() {
        EpaySettings settings = settings();
        SubscriptionPlanEntity plan = plan();
        when(settingsResolver.resolveConfigured()).thenReturn(settings);
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userRepository.findById(7)).thenReturn(Optional.of(new UserEntity()));
        when(tradeNumberGenerator.createSubscriptionTradeNo(7)).thenReturn("SUBUSR7NOabc1000");
        when(paymentUrlBuilder.buildSubscriptionNotifyUrl(settings)).thenReturn("https://api.example.com/notify");
        when(paymentUrlBuilder.buildSubscriptionReturnUrl(settings)).thenReturn("https://api.example.com/return");
        EpayPaymentForm expectedForm = new EpayPaymentForm("https://pay.example.com/submit.php", Map.of("sign", "x"));
        when(protocolClient.createPaymentForm(
                org.mockito.ArgumentMatchers.eq(settings), org.mockito.ArgumentMatchers.any()))
                .thenReturn(expectedForm);

        EpayPaymentForm result = service.createPayment(7, 2, "alipay");

        assertThat(result).isSameAs(expectedForm);
        ArgumentCaptor<SubscriptionOrderEntity> orderCaptor = ArgumentCaptor.forClass(SubscriptionOrderEntity.class);
        verify(orderRepository).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getStatus()).isEqualTo("pending");
        assertThat(orderCaptor.getValue().getPaymentProvider()).isEqualTo("epay");
        assertThat(orderCaptor.getValue().getMoney()).isEqualTo(12.34D);
        ArgumentCaptor<EpayPurchaseRequest> requestCaptor = ArgumentCaptor.forClass(EpayPurchaseRequest.class);
        verify(protocolClient).createPaymentForm(org.mockito.ArgumentMatchers.eq(settings), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getName()).isEqualTo("SUB:Pro");
    }

    @Test
    void successfulNotifyCompletesExistingOrderAndWritesBusinessLog() {
        EpayCallbackPayload payload = new EpayCallbackPayload(
                "alipay", "gateway-1", "SUBUSR7NOabc1000", "SUB:Pro", "12.34", "TRADE_SUCCESS");
        when(settingsResolver.resolveConfigured()).thenReturn(settings());
        when(protocolClient.verifyCallback(org.mockito.ArgumentMatchers.anyMap(), org.mockito.ArgumentMatchers.eq("secret")))
                .thenReturn(Optional.of(payload));
        SubscriptionCompletionResult completion = new SubscriptionCompletionResult(
                false, 9, 7, "Pro", new BigDecimal("12.34"), "alipay");
        when(transactionService.completeEpayOrder(
                org.mockito.ArgumentMatchers.eq("SUBUSR7NOabc1000"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq("alipay"))).thenReturn(completion);

        boolean completed = service.handleNotify(Map.of("sign", "x"), "127.0.0.1");

        assertThat(completed).isTrue();
        verify(purchaseLogService).recordOrderCompletion(completion);
    }

    private EpaySettings settings() {
        EpayPaymentMethod method = new EpayPaymentMethod();
        method.setName("支付宝");
        method.setType("alipay");
        return new EpaySettings(
                URI.create("https://pay.example.com"), "1001", "secret",
                "https://app.example.com", "https://api.example.com", "classic",
                BigDecimal.ONE, 1L, Map.of("default", BigDecimal.ONE),
                Map.of(), List.of(), List.of(method));
    }

    private SubscriptionPlanEntity plan() {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setTitle("Pro");
        plan.setPriceAmount(new BigDecimal("12.34"));
        plan.setEnabled(true);
        return plan;
    }
}
