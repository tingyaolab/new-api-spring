package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.topup.MockPaymentSessionService;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockPaymentSession;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.subscription.payment.model.MockSubscriptionOrderResult;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionBalancePurchaseResult;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;

/** 编排本地模拟订阅订单和 Go 等价的余额购买入口。 */
@Service
public class SubscriptionPaymentService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionPaymentService.class);
    private static final String MOCK_PAYMENT = "mock";

    private final PaymentComplianceService paymentComplianceService;
    private final MockTopupSettingsService mockTopupSettingsService;
    private final MockPaymentSessionService mockPaymentSessionService;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionOrderRepository subscriptionOrderRepository;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final UserRepository userRepository;
    private final TopupRepository topupRepository;
    private final SubscriptionActivationService subscriptionActivationService;
    private final SubscriptionPurchaseTransactionService purchaseTransactionService;
    private final SubscriptionPurchaseLogService purchaseLogService;
    private final Clock clock;

    public SubscriptionPaymentService(PaymentComplianceService paymentComplianceService,
                                      MockTopupSettingsService mockTopupSettingsService,
                                      MockPaymentSessionService mockPaymentSessionService,
                                      SubscriptionPlanRepository subscriptionPlanRepository,
                                      SubscriptionOrderRepository subscriptionOrderRepository,
                                      UserSubscriptionRepository userSubscriptionRepository,
                                      UserRepository userRepository,
                                      TopupRepository topupRepository,
                                      SubscriptionActivationService subscriptionActivationService,
                                      SubscriptionPurchaseTransactionService purchaseTransactionService,
                                      SubscriptionPurchaseLogService purchaseLogService,
                                      Clock clock) {
        this.paymentComplianceService = paymentComplianceService;
        this.mockTopupSettingsService = mockTopupSettingsService;
        this.mockPaymentSessionService = mockPaymentSessionService;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.subscriptionOrderRepository = subscriptionOrderRepository;
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.userRepository = userRepository;
        this.topupRepository = topupRepository;
        this.subscriptionActivationService = subscriptionActivationService;
        this.purchaseTransactionService = purchaseTransactionService;
        this.purchaseLogService = purchaseLogService;
        this.clock = clock;
    }

    public MockSubscriptionOrderResult createMockOrder(Integer userId, Integer planId) {
        paymentComplianceService.requireConfirmed();
        mockTopupSettingsService.requireEnabled();
        validateUserAndPlanId(userId, planId);
        requireCorePersistence();

        SubscriptionPlanEntity plan = subscriptionPlanRepository.findById(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Subscription plan was not found"));
        if (!Boolean.TRUE.equals(plan.getEnabled())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用");
        }
        if (userRepository.findById(userId).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        subscriptionActivationService.validatePurchaseLimit(userId, plan);

        MockPaymentSession paymentSession = mockPaymentSessionService.createSubscriptionSession(userId);
        BigDecimal money = plan.getPriceAmount() == null ? BigDecimal.ZERO : plan.getPriceAmount();
        SubscriptionOrderEntity order = new SubscriptionOrderEntity();
        order.setUserId(userId);
        order.setPlanId(plan.getId());
        order.setMoney(money.doubleValue());
        order.setTradeNo(paymentSession.getTradeNo());
        order.setPaymentMethod(MOCK_PAYMENT);
        order.setPaymentProvider(MOCK_PAYMENT);
        order.setStatus(TopupOrderStatus.PENDING.getValue());
        order.setProviderPayload("mock_session_id=" + paymentSession.getSessionId());
        order.setCreateTime(clock.instant().getEpochSecond());
        order.setCompleteTime(0L);
        subscriptionOrderRepository.insert(order);

        LOGGER.info("Mock subscription order created, userId={}, planId={}, tradeNo={}, money={}",
                userId, planId, order.getTradeNo(), money);
        return new MockSubscriptionOrderResult(
                order.getTradeNo(), paymentSession.getSessionId(), order.getStatus(), money);
    }

    public SubscriptionCompletionResult completeMockOrder(String tradeNo, Integer administratorId) {
        if (administratorId == null || administratorId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Administrator authentication required");
        }
        if (tradeNo == null || tradeNo.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Trade number must not be blank");
        }
        requireCorePersistence();
        if (!topupRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Topup persistence is not available");
        }
        SubscriptionCompletionResult result = purchaseTransactionService.completeMockOrder(
                tradeNo.trim(), administratorId);
        if (!result.isAlreadyCompleted()) {
            purchaseLogService.recordMockCompletion(result);
            LOGGER.info("Mock subscription order completed, tradeNo={}, userId={}, administratorId={}, subscriptionId={}",
                    tradeNo.trim(), result.getUserId(), administratorId, result.getUserSubscriptionId());
        }
        return result;
    }

    public void purchaseWithBalance(Integer userId, Integer planId) {
        paymentComplianceService.requireConfirmed();
        validateUserAndPlanId(userId, planId);
        requireCorePersistence();
        SubscriptionBalancePurchaseResult result = purchaseTransactionService.purchaseWithBalance(userId, planId);
        purchaseLogService.recordBalancePurchase(result);
        LOGGER.info("Subscription purchased with balance, userId={}, planId={}, chargedQuota={}",
                userId, planId, result.getChargedQuota());
    }

    private void validateUserAndPlanId(Integer userId, Integer planId) {
        if (userId == null || userId <= 0 || planId == null || planId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
    }

    private void requireCorePersistence() {
        if (!subscriptionPlanRepository.isPersistenceAvailable()
                || !subscriptionOrderRepository.isPersistenceAvailable()
                || !userSubscriptionRepository.isPersistenceAvailable()
                || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Subscription payment persistence is not available");
        }
    }
}
