package com.tingyao.ai.newapi.domain.subscription.plan;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/** 提供用户端与管理端的套餐列表查询。 */
@Service
public class SubscriptionPlanQueryService {

    private final PaymentComplianceService paymentComplianceService;
    private final SubscriptionPlanRepository subscriptionPlanRepository;

    public SubscriptionPlanQueryService(PaymentComplianceService paymentComplianceService,
                                        SubscriptionPlanRepository subscriptionPlanRepository) {
        this.paymentComplianceService = paymentComplianceService;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
    }

    public List<SubscriptionPlanEntity> listPublicPlans() {
        if (!paymentComplianceService.isConfirmed()) {
            return List.of();
        }
        ensurePersistenceAvailable();
        List<SubscriptionPlanEntity> plans = subscriptionPlanRepository.findEnabledPlans();
        normalizeNullableDefaults(plans);
        return plans;
    }

    public List<SubscriptionPlanEntity> listAllPlans() {
        ensurePersistenceAvailable();
        List<SubscriptionPlanEntity> plans = subscriptionPlanRepository.findAllPlans();
        normalizeNullableDefaults(plans);
        return plans;
    }

    private void normalizeNullableDefaults(List<SubscriptionPlanEntity> plans) {
        // Go 在数据库读取及缓存命中后统一把两个空指针开关补为 true。
        for (SubscriptionPlanEntity plan : plans) {
            if (plan.getAllowBalancePay() == null) {
                plan.setAllowBalancePay(true);
            }
            if (plan.getAllowWalletOverflow() == null) {
                plan.setAllowWalletOverflow(true);
            }
        }
    }

    private void ensurePersistenceAvailable() {
        if (!subscriptionPlanRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Subscription plan persistence is not available");
        }
    }
}
