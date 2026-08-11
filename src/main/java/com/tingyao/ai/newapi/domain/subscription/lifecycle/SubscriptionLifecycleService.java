package com.tingyao.ai.newapi.domain.subscription.lifecycle;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.subscription.schedule.SubscriptionScheduleCalculator;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPreConsumeRecordRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 处理订阅到期、周期额度重置与预扣记录清理。 */
@Service
public class SubscriptionLifecycleService {

    private static final int DEFAULT_BATCH_SIZE = 200;
    private static final long DEFAULT_PRE_CONSUME_RETENTION_SECONDS = 7L * 24 * 60 * 60;

    private final UserSubscriptionRepository userSubscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPreConsumeRecordRepository preConsumeRecordRepository;
    private final UserRepository userRepository;
    private final SubscriptionScheduleCalculator subscriptionScheduleCalculator;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public SubscriptionLifecycleService(UserSubscriptionRepository userSubscriptionRepository,
                                        SubscriptionPlanRepository subscriptionPlanRepository,
                                        SubscriptionPreConsumeRecordRepository preConsumeRecordRepository,
                                        UserRepository userRepository,
                                        SubscriptionScheduleCalculator subscriptionScheduleCalculator,
                                        Optional<PlatformTransactionManager> transactionManager,
                                        Clock clock) {
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.preConsumeRecordRepository = preConsumeRecordRepository;
        this.userRepository = userRepository;
        this.subscriptionScheduleCalculator = subscriptionScheduleCalculator;
        this.transactionTemplate = transactionManager.map(TransactionTemplate::new).orElse(null);
        this.clock = clock;
    }

    public boolean isPersistenceAvailable() {
        return userSubscriptionRepository.isPersistenceAvailable()
                && subscriptionPlanRepository.isPersistenceAvailable()
                && preConsumeRecordRepository.isPersistenceAvailable()
                && userRepository.isPersistenceAvailable();
    }

    public int expireDueSubscriptions(int limit) {
        int batchSize = resolveBatchSize(limit);
        long now = resolveCurrentTimestamp();
        // 候选扫描不加锁，真正变更留给每个用户各自的短事务完成。
        List<UserSubscriptionEntity> dueSubscriptions = userSubscriptionRepository.findDueForExpiration(now, batchSize);
        if (dueSubscriptions.isEmpty()) {
            return 0;
        }

        Set<Integer> userIds = collectUserIds(dueSubscriptions);
        int expiredCount = 0;
        for (Integer userId : userIds) {
            // 同一用户的全部到期订阅和分组回退必须原子提交。
            Integer userExpiredCount = transactionTemplate().execute(
                    status -> expireDueSubscriptionsForUser(userId, now));
            expiredCount += userExpiredCount == null ? 0 : userExpiredCount;
        }
        return expiredCount;
    }

    public int resetDueSubscriptions(int limit) {
        int batchSize = resolveBatchSize(limit);
        long now = resolveCurrentTimestamp();
        // 周期重置以订阅记录为粒度，避免一个慢套餐锁住整批用户。
        List<UserSubscriptionEntity> dueSubscriptions = userSubscriptionRepository.findDueForReset(now, batchSize);
        if (dueSubscriptions.isEmpty()) {
            return 0;
        }

        int resetCount = 0;
        for (UserSubscriptionEntity candidate : dueSubscriptions) {
            SubscriptionPlanEntity plan = subscriptionPlanRepository.findById(candidate.getPlanId()).orElse(null);
            if (plan == null) {
                // Go 在套餐被删除时跳过该条候选，不阻断其余订阅。
                continue;
            }
            // 事务内会再次按下次重置时间条件锁定，处理并发抢先完成的情况。
            Boolean resetProcessed = transactionTemplate().execute(
                    status -> resetDueSubscription(candidate.getId(), plan, now));
            if (Boolean.TRUE.equals(resetProcessed)) {
                resetCount++;
            }
        }
        return resetCount;
    }

    public long cleanupPreConsumeRecords(long retentionSeconds) {
        long effectiveRetention = retentionSeconds <= 0
                ? DEFAULT_PRE_CONSUME_RETENTION_SECONDS
                : retentionSeconds;
        long cutoff = resolveCurrentTimestamp() - effectiveRetention;
        // 仅删除过期幂等记录，不影响仍可用于退款校验的近期记录。
        return preConsumeRecordRepository.deleteUpdatedBefore(cutoff);
    }

    private int expireDueSubscriptionsForUser(Integer userId, long now) {
        long updatedAt = clock.instant().getEpochSecond();
        int expiredCount = userSubscriptionRepository.expireDueByUser(userId, now, updatedAt);
        // 仍有有效升级订阅时，不能因为一批订阅到期而提前降级。
        if (userSubscriptionRepository.hasActiveUpgradedSubscription(userId, now)) {
            return expiredCount;
        }

        Optional<UserSubscriptionEntity> latestTransition = userSubscriptionRepository
                .findLatestExpiredGroupTransitionByUser(userId);
        if (latestTransition.isEmpty()) {
            return expiredCount;
        }
        // 只使用最近一次可定义分组迁移的过期订阅快照。
        downgradeUserGroupIfNeeded(userId, latestTransition.get());
        return expiredCount;
    }

    private void downgradeUserGroupIfNeeded(Integer userId, UserSubscriptionEntity subscription) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User was not found"));
        String currentGroup = trim(user.getUserGroup());
        String targetGroup = trim(subscription.getDowngradeGroup());
        if (targetGroup.isEmpty()) {
            String upgradeGroup = trim(subscription.getUpgradeGroup());
            String previousGroup = trim(subscription.getPrevUserGroup());
            // 没有显式降级组时，只允许回退真实发生过的升级。
            if (upgradeGroup.isEmpty() || previousGroup.isEmpty() || !currentGroup.equals(upgradeGroup)) {
                return;
            }
            targetGroup = previousGroup;
        }
        if (targetGroup.isEmpty() || targetGroup.equals(currentGroup)) {
            return;
        }
        userRepository.updateGroup(userId, targetGroup);
    }

    private boolean resetDueSubscription(Integer subscriptionId, SubscriptionPlanEntity plan, long now) {
        if (subscriptionId == null) {
            return false;
        }
        Optional<UserSubscriptionEntity> lockedSubscription = userSubscriptionRepository
                .findDueForResetByIdForUpdate(subscriptionId, now);
        if (lockedSubscription.isEmpty()) {
            return false;
        }

        UserSubscriptionEntity subscription = lockedSubscription.get();
        long currentNextResetTime = defaultLong(subscription.getNextResetTime());
        if (currentNextResetTime > now) {
            return true;
        }
        long baseTimestamp = defaultLong(subscription.getLastResetTime());
        if (baseTimestamp <= 0) {
            baseTimestamp = defaultLong(subscription.getStartTime());
        }

        long nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(
                baseTimestamp, defaultLong(subscription.getEndTime()), plan);
        boolean advanced = false;
        // 可能错过多个周期，必须持续推进到未来时间点而非只加一次。
        while (nextResetTime > 0 && nextResetTime <= now) {
            advanced = true;
            baseTimestamp = nextResetTime;
            nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(
                    baseTimestamp, defaultLong(subscription.getEndTime()), plan);
        }

        if (!advanced) {
            // 仅补齐缺失的下次重置时间，不能误清零尚未跨周期的额度。
            if (currentNextResetTime == 0 && nextResetTime > 0) {
                subscription.setLastResetTime(baseTimestamp);
                subscription.setNextResetTime(nextResetTime);
                subscription.setUpdatedAt(clock.instant().getEpochSecond());
                userSubscriptionRepository.update(subscription);
            }
            return true;
        }

        subscription.setAmountUsed(0L);
        subscription.setLastResetTime(baseTimestamp);
        subscription.setNextResetTime(nextResetTime);
        subscription.setUpdatedAt(clock.instant().getEpochSecond());
        userSubscriptionRepository.update(subscription);
        return true;
    }

    private Set<Integer> collectUserIds(List<UserSubscriptionEntity> subscriptions) {
        Set<Integer> userIds = new LinkedHashSet<>();
        for (UserSubscriptionEntity subscription : subscriptions) {
            Integer userId = subscription.getUserId();
            if (userId != null && userId > 0) {
                userIds.add(userId);
            }
        }
        return userIds;
    }

    private int resolveBatchSize(int limit) {
        return limit <= 0 ? DEFAULT_BATCH_SIZE : limit;
    }

    private long resolveCurrentTimestamp() {
        // 生命周期判断以数据库时间为准，避免多节点系统时钟差异导致提前处理。
        long databaseTimestamp = userSubscriptionRepository.getDatabaseTimestamp();
        return databaseTimestamp > 0 ? databaseTimestamp : clock.instant().getEpochSecond();
    }

    private TransactionTemplate transactionTemplate() {
        if (transactionTemplate == null) {
            // 无数据源模式不会启动维护循环；若被误调用则明确暴露配置问题。
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Subscription transaction manager is not available");
        }
        return transactionTemplate;
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
