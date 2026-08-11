package com.tingyao.ai.newapi.domain.subscription.payment.epay;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.constant.PaymentProviderConstants;
import com.tingyao.ai.newapi.domain.payment.epay.EpayPaymentUrlBuilder;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTradeNumberGenerator;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettingsResolver;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPurchaseRequest;
import com.tingyao.ai.newapi.domain.payment.epay.protocol.EpayProtocolClient;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionActivationService;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPurchaseLogService;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPurchaseTransactionService;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/** 编排 Epay 订阅下单、异步通知和浏览器返回。 */
@Service
public class EpaySubscriptionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EpaySubscriptionService.class);

    private final PaymentComplianceService paymentComplianceService;
    private final EpaySettingsResolver settingsResolver;
    private final EpayProtocolClient protocolClient;
    private final EpayPaymentUrlBuilder paymentUrlBuilder;
    private final EpayTradeNumberGenerator tradeNumberGenerator;
    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final SubscriptionActivationService activationService;
    private final SubscriptionPurchaseTransactionService transactionService;
    private final SubscriptionPurchaseLogService purchaseLogService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public EpaySubscriptionService(PaymentComplianceService paymentComplianceService,
                                   EpaySettingsResolver settingsResolver,
                                   EpayProtocolClient protocolClient,
                                   EpayPaymentUrlBuilder paymentUrlBuilder,
                                   EpayTradeNumberGenerator tradeNumberGenerator,
                                   SubscriptionPlanRepository planRepository,
                                   SubscriptionOrderRepository orderRepository,
                                   UserRepository userRepository,
                                   SubscriptionActivationService activationService,
                                   SubscriptionPurchaseTransactionService transactionService,
                                   SubscriptionPurchaseLogService purchaseLogService,
                                   ObjectMapper objectMapper,
                                   Clock clock) {
        this.paymentComplianceService = paymentComplianceService;
        this.settingsResolver = settingsResolver;
        this.protocolClient = protocolClient;
        this.paymentUrlBuilder = paymentUrlBuilder;
        this.tradeNumberGenerator = tradeNumberGenerator;
        this.planRepository = planRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.activationService = activationService;
        this.transactionService = transactionService;
        this.purchaseLogService = purchaseLogService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public EpayPaymentForm createPayment(Integer userId, Integer planId, String paymentMethod) {
        paymentComplianceService.requireConfirmed();
        validateRequest(userId, planId, paymentMethod);
        requirePersistence();
        EpaySettings settings = settingsResolver.resolveConfigured();
        if (!settings.supportsPaymentMethod(paymentMethod)) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.PAYMENT_METHOD_NOT_EXISTS);
        }

        SubscriptionPlanEntity plan = planRepository.findById(planId)
                .orElseThrow(() -> new I18nBusinessException(
                        ErrorCode.NOT_FOUND, I18nMessageKeys.SUBSCRIPTION_INVALID_ID));
        validatePlanAndUser(userId, plan);
        String tradeNo = tradeNumberGenerator.createSubscriptionTradeNo(userId);
        SubscriptionOrderEntity order = buildPendingOrder(userId, plan, tradeNo, paymentMethod.trim());
        try {
            // Go 订阅链先写 pending 订单，再生成支付表单。
            orderRepository.insert(order);
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to create Epay subscription order, userId={}, planId={}, tradeNo={}",
                    userId, planId, tradeNo, exception);
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.PAYMENT_CREATE_FAILED);
        }

        EpayPurchaseRequest purchaseRequest = new EpayPurchaseRequest(
                paymentMethod.trim(),
                tradeNo,
                "SUB:" + plan.getTitle(),
                BigDecimal.valueOf(order.getMoney()),
                paymentUrlBuilder.buildSubscriptionNotifyUrl(settings),
                paymentUrlBuilder.buildSubscriptionReturnUrl(settings)
        );
        try {
            EpayPaymentForm form = protocolClient.createPaymentForm(settings, purchaseRequest);
            LOGGER.info("Epay subscription order created, userId={}, planId={}, tradeNo={}, paymentMethod={}",
                    userId, planId, tradeNo, paymentMethod);
            return form;
        } catch (RuntimeException exception) {
            orderRepository.expirePendingEpayOrder(tradeNo, clock.instant().getEpochSecond());
            LOGGER.error("Failed to create Epay subscription form, userId={}, planId={}, tradeNo={}",
                    userId, planId, tradeNo, exception);
            throw new I18nBusinessException(ErrorCode.BAD_GATEWAY, I18nMessageKeys.PAYMENT_START_FAILED);
        }
    }

    /** 通知仅在完成事务后返回 true，支付平台可据此决定是否重试。 */
    public boolean handleNotify(Map<String, String> parameters, String clientIp) {
        String tradeNo = value(parameters, "out_trade_no");
        try {
            Optional<EpayCallbackPayload> verified = verify(parameters);
            if (verified.isEmpty() || !EpayProtocolClient.TRADE_SUCCESS.equals(verified.get().getTradeStatus())) {
                LOGGER.warn("Epay subscription notify rejected, tradeNo={}, clientIp={}", tradeNo, clientIp);
                return false;
            }
            completeOrder(verified.get());
            return true;
        } catch (RuntimeException exception) {
            LOGGER.error("Epay subscription notify failed, tradeNo={}, clientIp={}", tradeNo, clientIp, exception);
            return false;
        }
    }

    /** 返回 success、pending 或 fail，供浏览器返回入口拼接跳转地址。 */
    public String handleReturn(Map<String, String> parameters, String clientIp) {
        String tradeNo = value(parameters, "out_trade_no");
        try {
            Optional<EpayCallbackPayload> verified = verify(parameters);
            if (verified.isEmpty()) {
                return "fail";
            }
            EpayCallbackPayload payload = verified.get();
            if (!EpayProtocolClient.TRADE_SUCCESS.equals(payload.getTradeStatus())) {
                return "pending";
            }
            completeOrder(payload);
            return "success";
        } catch (RuntimeException exception) {
            LOGGER.error("Epay subscription return failed, tradeNo={}, clientIp={}", tradeNo, clientIp, exception);
            return "fail";
        }
    }

    private Optional<EpayCallbackPayload> verify(Map<String, String> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return Optional.empty();
        }
        EpaySettings settings = settingsResolver.resolveConfigured();
        return protocolClient.verifyCallback(parameters, settings.getMerchantKey());
    }

    private void completeOrder(EpayCallbackPayload payload) {
        SubscriptionCompletionResult result = transactionService.completeEpayOrder(
                payload.getServiceTradeNo(), serializePayload(payload), payload.getType());
        if (!result.isAlreadyCompleted()) {
            purchaseLogService.recordOrderCompletion(result);
        }
    }

    private String serializePayload(EpayCallbackPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload.toProviderPayload());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize Epay callback payload", exception);
        }
    }

    private SubscriptionOrderEntity buildPendingOrder(Integer userId,
                                                       SubscriptionPlanEntity plan,
                                                       String tradeNo,
                                                       String paymentMethod) {
        SubscriptionOrderEntity order = new SubscriptionOrderEntity();
        order.setUserId(userId);
        order.setPlanId(plan.getId());
        order.setMoney(plan.getPriceAmount().doubleValue());
        order.setTradeNo(tradeNo);
        order.setPaymentMethod(paymentMethod);
        order.setPaymentProvider(PaymentProviderConstants.EPAY);
        order.setStatus(TopupOrderStatus.PENDING.getValue());
        order.setProviderPayload("");
        order.setCreateTime(clock.instant().getEpochSecond());
        order.setCompleteTime(0L);
        return order;
    }

    private void validateRequest(Integer userId, Integer planId, String paymentMethod) {
        if (userId == null || userId <= 0) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        if (planId == null || planId <= 0 || paymentMethod == null || paymentMethod.isBlank()) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
    }

    private void validatePlanAndUser(Integer userId, SubscriptionPlanEntity plan) {
        if (!Boolean.TRUE.equals(plan.getEnabled())) {
            throw new I18nBusinessException(ErrorCode.BUSINESS_ERROR, I18nMessageKeys.SUBSCRIPTION_NOT_ENABLED);
        }
        BigDecimal price = plan.getPriceAmount() == null ? BigDecimal.ZERO : plan.getPriceAmount();
        if (price.compareTo(new BigDecimal("0.01")) < 0) {
            throw new I18nBusinessException(ErrorCode.BUSINESS_ERROR, I18nMessageKeys.PAYMENT_AMOUNT_TOO_LOW);
        }
        if (userRepository.findById(userId).isEmpty()) {
            throw new I18nBusinessException(ErrorCode.NOT_FOUND, I18nMessageKeys.USER_NOT_EXISTS);
        }
        activationService.validatePurchaseLimit(userId, plan);
    }

    private void requirePersistence() {
        if (!planRepository.isPersistenceAvailable()
                || !orderRepository.isPersistenceAvailable()
                || !userRepository.isPersistenceAvailable()) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.PAYMENT_CREATE_FAILED);
        }
    }

    private String value(Map<String, String> parameters, String key) {
        if (parameters == null) {
            return "";
        }
        String value = parameters.get(key);
        return value == null ? "" : value;
    }
}
