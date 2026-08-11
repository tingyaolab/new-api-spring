package com.tingyao.ai.newapi.domain.subscription.plan;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 处理管理员套餐创建、全量更新与启停。 */
@Service
public class SubscriptionPlanManagementService {

    private static final BigDecimal MAX_PRICE = new BigDecimal("9999");
    private static final String CUSTOM_DURATION = "custom";
    private static final String CUSTOM_RESET = "custom";

    private final PaymentComplianceService paymentComplianceService;
    private final BillingRatioService billingRatioService;
    private final SubscriptionPlanRepository subscriptionPlanRepository;

    public SubscriptionPlanManagementService(PaymentComplianceService paymentComplianceService,
                                             BillingRatioService billingRatioService,
                                             SubscriptionPlanRepository subscriptionPlanRepository) {
        this.paymentComplianceService = paymentComplianceService;
        this.billingRatioService = billingRatioService;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
    }

    public SubscriptionPlanEntity create(SubscriptionPlanEntity plan) {
        requireWritable();
        plan.setId(null);
        normalizeAndValidate(plan);
        // GORM 的 bool default:true 会让创建请求中的 false 也落为数据库默认 true。
        plan.setEnabled(true);
        if (plan.getAllowBalancePay() == null) {
            plan.setAllowBalancePay(true);
        }
        if (plan.getAllowWalletOverflow() == null) {
            plan.setAllowWalletOverflow(true);
        }
        long now = Instant.now().getEpochSecond();
        plan.setCreatedAt(now);
        plan.setUpdatedAt(now);
        subscriptionPlanRepository.insert(plan);
        return plan;
    }

    @Transactional
    public void update(Integer id, SubscriptionPlanEntity plan) {
        requireWritable();
        validateId(id);
        boolean updateAllowBalancePay = plan.getAllowBalancePay() != null;
        boolean updateAllowWalletOverflow = plan.getAllowWalletOverflow() != null;
        plan.setId(id);
        normalizeAndValidate(plan);
        plan.setUpdatedAt(Instant.now().getEpochSecond());
        // 不检查受影响行数，保持 Go 对不存在 ID 仍返回成功的行为。
        subscriptionPlanRepository.updatePlan(plan, updateAllowBalancePay, updateAllowWalletOverflow);
    }

    public void updateStatus(Integer id, Boolean enabled) {
        requireWritable();
        validateId(id);
        if (enabled == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        subscriptionPlanRepository.updateStatus(id, enabled, Instant.now().getEpochSecond());
    }

    private void normalizeAndValidate(SubscriptionPlanEntity plan) {
        if (plan.getTitle() == null || plan.getTitle().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "套餐标题不能为空");
        }
        if (plan.getPriceAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "价格不能为负数");
        }
        if (plan.getPriceAmount().compareTo(MAX_PRICE) > 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "价格不能超过9999");
        }
        plan.setCurrency("USD");
        if (plan.getDurationUnit().isEmpty()) {
            plan.setDurationUnit("month");
        }
        if (plan.getDurationValue() <= 0 && !CUSTOM_DURATION.equals(plan.getDurationUnit())) {
            plan.setDurationValue(1);
        }
        if (plan.getMaxPurchasePerUser() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "购买上限不能为负数");
        }
        if (plan.getTotalAmount() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "总额度不能为负数");
        }
        plan.setUpgradeGroup(normalizeGroup(plan.getUpgradeGroup(), "升级分组不存在"));
        plan.setDowngradeGroup(normalizeGroup(plan.getDowngradeGroup(), "降级分组不存在"));
        plan.setQuotaResetPeriod(normalizeResetPeriod(plan.getQuotaResetPeriod()));
        if (CUSTOM_RESET.equals(plan.getQuotaResetPeriod()) && plan.getQuotaResetCustomSeconds() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "自定义重置周期需大于0秒");
        }
    }

    private String normalizeGroup(String group, String errorMessage) {
        String normalizedGroup = group.trim();
        if (normalizedGroup.isEmpty()) {
            return normalizedGroup;
        }
        List<String> configuredGroups = billingRatioService.listConfiguredGroups();
        if (!configuredGroups.contains(normalizedGroup)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, errorMessage);
        }
        return normalizedGroup;
    }

    private String normalizeResetPeriod(String period) {
        String normalizedPeriod = period.trim();
        if ("daily".equals(normalizedPeriod)
                || "weekly".equals(normalizedPeriod)
                || "monthly".equals(normalizedPeriod)
                || CUSTOM_RESET.equals(normalizedPeriod)) {
            return normalizedPeriod;
        }
        return "never";
    }

    private void requireWritable() {
        paymentComplianceService.requireConfirmed();
        if (!subscriptionPlanRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Subscription plan persistence is not available");
        }
    }

    private void validateId(Integer id) {
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "无效的ID");
        }
    }
}
