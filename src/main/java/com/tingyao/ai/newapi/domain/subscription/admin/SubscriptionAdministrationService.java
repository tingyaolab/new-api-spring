package com.tingyao.ai.newapi.domain.subscription.admin;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionAdministrationResult;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionResetResult;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionActivationService;
import com.tingyao.ai.newapi.domain.subscription.schedule.SubscriptionScheduleCalculator;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 处理管理员创建、重置、作废和删除用户订阅的事务流程。 */
@Service
public class SubscriptionAdministrationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionAdministrationService.class);
    private static final String ACTIVE_STATUS = "active";
    private static final String CANCELLED_STATUS = "cancelled";

    private final PaymentComplianceService paymentComplianceService;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final UserRepository userRepository;
    private final SubscriptionActivationService subscriptionActivationService;
    private final SubscriptionScheduleCalculator subscriptionScheduleCalculator;
    private final Clock clock;

    public SubscriptionAdministrationService(PaymentComplianceService paymentComplianceService,
                                             SubscriptionPlanRepository subscriptionPlanRepository,
                                             UserSubscriptionRepository userSubscriptionRepository,
                                             UserRepository userRepository,
                                             SubscriptionActivationService subscriptionActivationService,
                                             SubscriptionScheduleCalculator subscriptionScheduleCalculator,
                                             Clock clock) {
        this.paymentComplianceService = paymentComplianceService;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.userRepository = userRepository;
        this.subscriptionActivationService = subscriptionActivationService;
        this.subscriptionScheduleCalculator = subscriptionScheduleCalculator;
        this.clock = clock;
    }

    public List<UserSubscriptionEntity> listUserSubscriptions(Integer userId) {
        validateUserId(userId);
        requireSubscriptionPersistence();
        // 管理端必须同时看到有效、到期和已取消的历史订阅。
        return userSubscriptionRepository.findAllByUserId(userId);
    }

    @Transactional
    public SubscriptionAdministrationResult bindSubscription(Integer userId, Integer planId) {
        paymentComplianceService.requireConfirmed();
        if (!isPositive(userId) || !isPositive(planId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        return createSubscription(userId, planId);
    }

    @Transactional
    public SubscriptionAdministrationResult createUserSubscription(Integer userId, Integer planId) {
        paymentComplianceService.requireConfirmed();
        validateUserId(userId);
        if (!isPositive(planId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        return createSubscription(userId, planId);
    }

    @Transactional
    public SubscriptionResetResult resetUserSubscriptionsByPlan(Integer userId,
                                                                 Integer planId,
                                                                 boolean advanceResetTime) {
        validateUserId(userId);
        validatePlanId(planId, "参数错误");
        requireCorePersistence();
        SubscriptionPlanEntity plan = findPlan(planId);
        long now = resolveCurrentTimestamp();
        // 锁定同一用户同一套餐的有效订阅，避免和扣费或其他管理员重置交叉覆盖。
        List<UserSubscriptionEntity> subscriptions = userSubscriptionRepository
                .findActiveByUserAndPlanForUpdate(userId, planId, now);
        if (subscriptions.isEmpty()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该用户没有有效的此套餐订阅");
        }
        return resetSubscriptions(plan, subscriptions, now, advanceResetTime);
    }

    @Transactional
    public SubscriptionResetResult resetPlanSubscriptions(Integer planId, boolean advanceResetTime) {
        validatePlanId(planId, "无效的ID");
        requireCorePersistence();
        SubscriptionPlanEntity plan = findPlan(planId);
        long now = resolveCurrentTimestamp();
        // 排序并锁定整个套餐的有效订阅，确保批量重置顺序与 Go 保持一致。
        List<UserSubscriptionEntity> subscriptions = userSubscriptionRepository.findActiveByPlanForUpdate(planId, now);
        SubscriptionResetResult result = resetSubscriptions(plan, subscriptions, now, advanceResetTime);
        LOGGER.info("Subscription plan quota reset completed, planId={}, resetCount={}, userCount={}, advanceResetTime={}",
                result.getPlanId(), result.getResetCount(), result.getUserCount(), result.isAdvanceResetTime());
        return result;
    }

    @Transactional
    public SubscriptionAdministrationResult invalidateUserSubscription(Integer subscriptionId) {
        validateSubscriptionId(subscriptionId);
        requireCorePersistence();
        long now = resolveCurrentTimestamp();
        UserSubscriptionEntity subscription = findSubscriptionForUpdate(subscriptionId);
        // 先写取消状态，再按剩余有效升级订阅决定是否降级。
        subscription.setStatus(CANCELLED_STATUS);
        subscription.setEndTime(now);
        subscription.setUpdatedAt(now);
        userSubscriptionRepository.update(subscription);
        String downgradeGroup = downgradeUserGroupIfNeeded(subscription, now);
        return new SubscriptionAdministrationResult(buildDowngradeMessage(downgradeGroup));
    }

    @Transactional
    public SubscriptionAdministrationResult deleteUserSubscription(Integer subscriptionId) {
        validateSubscriptionId(subscriptionId);
        requireCorePersistence();
        long now = resolveCurrentTimestamp();
        UserSubscriptionEntity subscription = findSubscriptionForUpdate(subscriptionId);
        // 物理删除前必须保留快照信息，供用户组降级规则判断。
        String downgradeGroup = downgradeUserGroupIfNeeded(subscription, now);
        userSubscriptionRepository.deleteById(subscriptionId);
        return new SubscriptionAdministrationResult(buildDowngradeMessage(downgradeGroup));
    }

    private SubscriptionAdministrationResult createSubscription(Integer userId, Integer planId) {
        requireCorePersistence();
        SubscriptionPlanEntity plan = findPlan(planId);
        // 创建路径统一复用支付完成时使用的套餐快照激活逻辑。
        subscriptionActivationService.activate(userId, plan, "admin");
        String upgradeGroup = trim(plan.getUpgradeGroup());
        String message = upgradeGroup.isEmpty() ? null : "用户分组将升级到 " + upgradeGroup;
        return new SubscriptionAdministrationResult(message);
    }

    private SubscriptionResetResult resetSubscriptions(SubscriptionPlanEntity plan,
                                                        List<UserSubscriptionEntity> subscriptions,
                                                        long now,
                                                        boolean advanceResetTime) {
        Set<Integer> affectedUserIds = new LinkedHashSet<>();
        for (UserSubscriptionEntity subscription : subscriptions) {
            subscription.setAmountUsed(0L);
            if (advanceResetTime) {
                // 手工推进时从当前时间重新计算下一个套餐周期。
                long nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(
                        now, defaultLong(subscription.getEndTime()), plan);
                subscription.setNextResetTime(nextResetTime);
                subscription.setLastResetTime(nextResetTime > 0 ? now : 0L);
            }
            subscription.setUpdatedAt(now);
            userSubscriptionRepository.update(subscription);
            affectedUserIds.add(subscription.getUserId());
        }
        return new SubscriptionResetResult(
                plan.getId(),
                subscriptions.size(),
                subscriptions.size(),
                affectedUserIds.size(),
                advanceResetTime,
                plan.getTitle(),
                List.copyOf(affectedUserIds));
    }

    private String downgradeUserGroupIfNeeded(UserSubscriptionEntity subscription, long now) {
        String downgradeGroup = trim(subscription.getDowngradeGroup());
        String upgradeGroup = trim(subscription.getUpgradeGroup());
        if (downgradeGroup.isEmpty() && upgradeGroup.isEmpty()) {
            return null;
        }
        // 其他有效升级订阅仍存在时，不得提前回退用户分组。
        if (userSubscriptionRepository.hasOtherActiveUpgradedSubscription(
                subscription.getUserId(), subscription.getId(), now)) {
            return null;
        }
        String currentGroup = userRepository.findById(subscription.getUserId())
                .map(UserEntity::getUserGroup)
                .orElse("");
        String targetGroup = downgradeGroup;
        if (targetGroup.isEmpty()) {
            // 显式降级组为空时，才回退到购买前保存的用户分组。
            if (!currentGroup.equals(upgradeGroup)) {
                return null;
            }
            targetGroup = trim(subscription.getPrevUserGroup());
        }
        if (targetGroup.isEmpty() || targetGroup.equals(currentGroup)) {
            return null;
        }
        userRepository.updateGroup(subscription.getUserId(), targetGroup);
        return targetGroup;
    }

    private SubscriptionPlanEntity findPlan(Integer planId) {
        return subscriptionPlanRepository.findById(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Subscription plan was not found"));
    }

    private UserSubscriptionEntity findSubscriptionForUpdate(Integer subscriptionId) {
        return userSubscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User subscription was not found"));
    }

    private void requireSubscriptionPersistence() {
        if (!userSubscriptionRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User subscription persistence is not available");
        }
    }

    private void requireCorePersistence() {
        requireSubscriptionPersistence();
        if (!subscriptionPlanRepository.isPersistenceAvailable() || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Subscription persistence is not available");
        }
    }

    private long resolveCurrentTimestamp() {
        long databaseTimestamp = userSubscriptionRepository.getDatabaseTimestamp();
        return databaseTimestamp > 0 ? databaseTimestamp : clock.instant().getEpochSecond();
    }

    private void validateUserId(Integer userId) {
        if (!isPositive(userId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "无效的用户ID");
        }
    }

    private void validatePlanId(Integer planId, String errorMessage) {
        if (!isPositive(planId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, errorMessage);
        }
    }

    private void validateSubscriptionId(Integer subscriptionId) {
        if (!isPositive(subscriptionId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "无效的订阅ID");
        }
    }

    private boolean isPositive(Integer value) {
        return value != null && value > 0;
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String buildDowngradeMessage(String downgradeGroup) {
        return downgradeGroup == null ? null : "用户分组将回退到 " + downgradeGroup;
    }
}
