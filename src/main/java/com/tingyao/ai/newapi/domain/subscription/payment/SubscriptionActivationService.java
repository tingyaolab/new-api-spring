package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.subscription.schedule.SubscriptionScheduleCalculator;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** 从套餐快照创建一条新的用户订阅。 */
@Service
public class SubscriptionActivationService {

    private final UserSubscriptionRepository userSubscriptionRepository;
    private final UserRepository userRepository;
    private final SubscriptionScheduleCalculator subscriptionScheduleCalculator;
    private final Clock clock;

    public SubscriptionActivationService(UserSubscriptionRepository userSubscriptionRepository,
                                         UserRepository userRepository,
                                         SubscriptionScheduleCalculator subscriptionScheduleCalculator,
                                         Clock clock) {
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.userRepository = userRepository;
        this.subscriptionScheduleCalculator = subscriptionScheduleCalculator;
        this.clock = clock;
    }

    public void validatePurchaseLimit(Integer userId, SubscriptionPlanEntity plan) {
        if (plan.getMaxPurchasePerUser() == null || plan.getMaxPurchasePerUser() <= 0) {
            return;
        }
        long purchaseCount = userSubscriptionRepository.countByUserAndPlan(userId, plan.getId());
        if (purchaseCount >= plan.getMaxPurchasePerUser()) {
            throw new I18nBusinessException(
                    ErrorCode.BUSINESS_ERROR, I18nMessageKeys.SUBSCRIPTION_PURCHASE_MAX);
        }
    }

    public UserSubscriptionEntity activate(Integer userId,
                                           SubscriptionPlanEntity plan,
                                           String source) {
        validateActivationArguments(userId, plan);
        validatePurchaseLimit(userId, plan);
        long now = resolveCurrentTimestamp();
        long endTime = subscriptionScheduleCalculator.calculateEndTime(now, plan);
        long nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(now, endTime, plan);
        String upgradeGroup = trim(plan.getUpgradeGroup());
        String previousGroup = upgradeUserGroup(userId, upgradeGroup);

        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setUserId(userId);
        subscription.setPlanId(plan.getId());
        subscription.setAmountTotal(defaultLong(plan.getTotalAmount()));
        subscription.setAmountUsed(0L);
        subscription.setStartTime(now);
        subscription.setEndTime(endTime);
        subscription.setStatus("active");
        subscription.setSource(source);
        subscription.setLastResetTime(nextResetTime > 0 ? now : 0L);
        subscription.setNextResetTime(nextResetTime);
        subscription.setUpgradeGroup(upgradeGroup);
        subscription.setPrevUserGroup(previousGroup);
        subscription.setDowngradeGroup(trim(plan.getDowngradeGroup()));
        subscription.setAllowWalletOverflow(plan.getAllowWalletOverflow() == null
                || plan.getAllowWalletOverflow());
        subscription.setCreatedAt(now);
        subscription.setUpdatedAt(now);
        userSubscriptionRepository.insert(subscription);
        return subscription;
    }

    private String upgradeUserGroup(Integer userId, String upgradeGroup) {
        if (upgradeGroup.isEmpty()) {
            return "";
        }
        String currentGroup = userRepository.findByIdForUpdate(userId)
                .map(UserEntity::getUserGroup)
                .orElse("");
        if (upgradeGroup.equals(currentGroup)) {
            return "";
        }
        userRepository.updateGroup(userId, upgradeGroup);
        return currentGroup;
    }

    private long resolveCurrentTimestamp() {
        long databaseTimestamp = userSubscriptionRepository.getDatabaseTimestamp();
        return databaseTimestamp > 0 ? databaseTimestamp : clock.instant().getEpochSecond();
    }

    private void validateActivationArguments(Integer userId, SubscriptionPlanEntity plan) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid user id");
        }
        if (plan == null || plan.getId() == null || plan.getId() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid plan");
        }
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

}
