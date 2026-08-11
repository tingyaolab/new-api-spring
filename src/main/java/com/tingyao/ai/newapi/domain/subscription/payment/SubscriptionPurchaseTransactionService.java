package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.payment.constant.PaymentProviderConstants;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionBalancePurchaseResult;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionOrderRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;

/** 承载订阅订单完成与余额购买的原子数据库操作。 */
@Service
public class SubscriptionPurchaseTransactionService {

    private static final String PAYMENT_METHOD_MOCK = "mock";
    private static final String PAYMENT_PROVIDER_MOCK = "mock";
    private static final String PAYMENT_METHOD_BALANCE = "balance";
    private static final String PAYMENT_PROVIDER_BALANCE = "balance";

    private final SubscriptionOrderRepository subscriptionOrderRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final UserRepository userRepository;
    private final TopupRepository topupRepository;
    private final SubscriptionActivationService subscriptionActivationService;
    private final SubscriptionBalanceQuotaCalculator balanceQuotaCalculator;
    private final Clock clock;

    public SubscriptionPurchaseTransactionService(SubscriptionOrderRepository subscriptionOrderRepository,
                                                  SubscriptionPlanRepository subscriptionPlanRepository,
                                                  UserRepository userRepository,
                                                  TopupRepository topupRepository,
                                                  SubscriptionActivationService subscriptionActivationService,
                                                  SubscriptionBalanceQuotaCalculator balanceQuotaCalculator,
                                                  Clock clock) {
        this.subscriptionOrderRepository = subscriptionOrderRepository;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.userRepository = userRepository;
        this.topupRepository = topupRepository;
        this.subscriptionActivationService = subscriptionActivationService;
        this.balanceQuotaCalculator = balanceQuotaCalculator;
        this.clock = clock;
    }

    @Transactional
    public SubscriptionCompletionResult completeMockOrder(String tradeNo, Integer administratorId) {
        return completeOrder(
                tradeNo,
                PAYMENT_PROVIDER_MOCK,
                null,
                null,
                administratorId
        );
    }

    /** Epay 回调通过行锁串行完成订单、订阅快照和 TopUp 镜像。 */
    @Transactional
    public SubscriptionCompletionResult completeEpayOrder(String tradeNo,
                                                           String providerPayload,
                                                           String actualPaymentMethod) {
        return completeOrder(
                tradeNo,
                PaymentProviderConstants.EPAY,
                providerPayload,
                actualPaymentMethod,
                null
        );
    }

    private SubscriptionCompletionResult completeOrder(String tradeNo,
                                                        String expectedProvider,
                                                        String providerPayload,
                                                        String actualPaymentMethod,
                                                        Integer administratorId) {
        // FOR UPDATE 保证同一订单的完成流程串行执行。
        SubscriptionOrderEntity order = subscriptionOrderRepository.findByTradeNoForUpdate(tradeNo)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Subscription order was not found"));
        if (!expectedProvider.equals(order.getPaymentProvider())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "payment method mismatch");
        }
        if (TopupOrderStatus.SUCCESS.getValue().equals(order.getStatus())) {
            return new SubscriptionCompletionResult(true, null, null, null, null, null);
        }
        if (!TopupOrderStatus.PENDING.getValue().equals(order.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "subscription order status invalid");
        }

        SubscriptionPlanEntity plan = findPlan(order.getPlanId());
        // 已创建订单即使套餐后来被禁用，仍允许补单。
        UserSubscriptionEntity subscription = subscriptionActivationService.activate(
                order.getUserId(), plan, "order");
        upsertTopupMirror(order);

        long completedAt = clock.instant().getEpochSecond();
        order.setStatus(TopupOrderStatus.SUCCESS.getValue());
        order.setCompleteTime(completedAt);
        if (providerPayload != null && !providerPayload.isBlank()) {
            order.setProviderPayload(providerPayload);
        } else if (administratorId != null) {
            order.setProviderPayload(appendCompletionPayload(order.getProviderPayload(), administratorId));
        }
        if (actualPaymentMethod != null && !actualPaymentMethod.isBlank()) {
            order.setPaymentMethod(actualPaymentMethod.trim());
        }
        subscriptionOrderRepository.update(order);
        return new SubscriptionCompletionResult(
                false,
                subscription.getId(),
                order.getUserId(),
                plan.getTitle(),
                money(order),
                order.getPaymentMethod()
        );
    }

    @Transactional
    public SubscriptionBalancePurchaseResult purchaseWithBalance(Integer userId, Integer planId) {
        SubscriptionPlanEntity plan = findPlan(planId);
        if (!Boolean.TRUE.equals(plan.getEnabled())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用");
        }
        BigDecimal priceAmount = plan.getPriceAmount() == null ? BigDecimal.ZERO : plan.getPriceAmount();
        if (priceAmount.signum() < 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐价格不能为负数");
        }
        if (Boolean.FALSE.equals(plan.getAllowBalancePay())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该套餐不允许使用余额兑换");
        }

        long requiredQuota = balanceQuotaCalculator.calculate(priceAmount);
        UserEntity user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User was not found"));
        long availableQuota = user.getQuota() == null ? 0L : user.getQuota();
        if (requiredQuota > availableQuota) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "余额不足");
        }
        if (requiredQuota > 0 && !userRepository.decreaseQuota(userId, (int) requiredQuota)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to decrease user quota");
        }

        subscriptionActivationService.activate(userId, plan, PAYMENT_METHOD_BALANCE);
        long now = clock.instant().getEpochSecond();
        SubscriptionOrderEntity order = new SubscriptionOrderEntity();
        order.setUserId(userId);
        order.setPlanId(plan.getId());
        order.setMoney(priceAmount.doubleValue());
        order.setTradeNo(createBalanceTradeNo(userId));
        order.setPaymentMethod(PAYMENT_METHOD_BALANCE);
        order.setPaymentProvider(PAYMENT_PROVIDER_BALANCE);
        order.setStatus(TopupOrderStatus.SUCCESS.getValue());
        order.setCreateTime(now);
        order.setCompleteTime(now);
        order.setProviderPayload("charged_quota=" + requiredQuota);
        subscriptionOrderRepository.insert(order);
        return new SubscriptionBalancePurchaseResult(userId, plan.getTitle(), priceAmount, (int) requiredQuota);
    }

    private void upsertTopupMirror(SubscriptionOrderEntity order) {
        TopupEntity topup = topupRepository.findByTradeNo(order.getTradeNo()).orElse(null);
        long completedAt = clock.instant().getEpochSecond();
        if (topup == null) {
            topup = new TopupEntity();
            topup.setUserId(order.getUserId());
            topup.setAmount(0L);
            topup.setMoney(money(order));
            topup.setTradeNo(order.getTradeNo());
            topup.setPaymentMethod(order.getPaymentMethod());
            topup.setPaymentProvider("");
            topup.setMockSessionId(null);
            topup.setStatus(TopupOrderStatus.SUCCESS.getValue());
            topup.setCreateTime(defaultLong(order.getCreateTime()));
            topup.setCompleteTime(completedAt);
            topupRepository.insert(topup);
            return;
        }
        if (topup.getPaymentMethod() == null || topup.getPaymentMethod().isEmpty()) {
            topup.setPaymentMethod(order.getPaymentMethod());
        } else if (!topup.getPaymentMethod().equals(order.getPaymentMethod())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "payment method mismatch");
        }
        topup.setMoney(money(order));
        if (defaultLong(topup.getCreateTime()) == 0L) {
            topup.setCreateTime(defaultLong(order.getCreateTime()));
        }
        topup.setCompleteTime(completedAt);
        topup.setStatus(TopupOrderStatus.SUCCESS.getValue());
        topupRepository.update(topup);
    }

    private SubscriptionPlanEntity findPlan(Integer planId) {
        return subscriptionPlanRepository.findById(planId)
                .map(this::normalizePlanDefaults)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Subscription plan was not found"));
    }

    private SubscriptionPlanEntity normalizePlanDefaults(SubscriptionPlanEntity plan) {
        if (plan.getAllowBalancePay() == null) {
            plan.setAllowBalancePay(true);
        }
        if (plan.getAllowWalletOverflow() == null) {
            plan.setAllowWalletOverflow(true);
        }
        return plan;
    }

    private String createBalanceTradeNo(Integer userId) {
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        long numericSuffix = Math.abs(System.currentTimeMillis() * 1_000_000L + System.nanoTime() % 1_000_000L);
        return "SUBBALUSR" + userId + "NO" + randomPart + numericSuffix;
    }

    private String appendCompletionPayload(String providerPayload, Integer administratorId) {
        String prefix = providerPayload == null || providerPayload.isBlank() ? "" : providerPayload + ";";
        return prefix + "completed_by=" + administratorId;
    }

    private BigDecimal money(SubscriptionOrderEntity order) {
        return order.getMoney() == null ? BigDecimal.ZERO : BigDecimal.valueOf(order.getMoney());
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }
}
