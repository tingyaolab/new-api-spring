package com.tingyao.ai.newapi.domain.subscription.lifecycle;

import com.tingyao.ai.newapi.domain.subscription.schedule.SubscriptionScheduleCalculator;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPreConsumeRecordRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionLifecycleServiceTest {

    private final UserSubscriptionRepository userSubscriptionRepository = mock(UserSubscriptionRepository.class);
    private final SubscriptionPlanRepository subscriptionPlanRepository = mock(SubscriptionPlanRepository.class);
    private final SubscriptionPreConsumeRecordRepository preConsumeRecordRepository = mock(SubscriptionPreConsumeRecordRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-24T08:00:00Z"), ZoneOffset.UTC);

    private SubscriptionLifecycleService subscriptionLifecycleService;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());
        subscriptionLifecycleService = new SubscriptionLifecycleService(
                userSubscriptionRepository,
                subscriptionPlanRepository,
                preConsumeRecordRepository,
                userRepository,
                new SubscriptionScheduleCalculator(),
                Optional.of(transactionManager),
                clock);
    }

    @Test
    void expireDueSubscriptionsExpiresAllUserRecordsAndDowngradesFromLatestSnapshot() {
        long now = 1_000L;
        UserSubscriptionEntity dueSubscription = subscription(11, 7, 2);
        UserSubscriptionEntity latestExpired = subscription(12, 7, 2);
        latestExpired.setUpgradeGroup("vip");
        latestExpired.setPrevUserGroup("default");
        UserEntity user = new UserEntity();
        user.setId(7);
        user.setUserGroup("vip");
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(now);
        when(userSubscriptionRepository.findDueForExpiration(now, 300)).thenReturn(List.of(dueSubscription));
        when(userSubscriptionRepository.expireDueByUser(7, now, clock.instant().getEpochSecond())).thenReturn(2);
        when(userSubscriptionRepository.hasActiveUpgradedSubscription(7, now)).thenReturn(false);
        when(userSubscriptionRepository.findLatestExpiredGroupTransitionByUser(7)).thenReturn(Optional.of(latestExpired));
        when(userRepository.findById(7)).thenReturn(Optional.of(user));

        int expiredCount = subscriptionLifecycleService.expireDueSubscriptions(300);

        assertThat(expiredCount).isEqualTo(2);
        verify(userRepository).updateGroup(7, "default");
    }

    @Test
    void expireDueSubscriptionsKeepsGroupWhenAnotherUpgradeIsStillActive() {
        long now = 1_000L;
        UserSubscriptionEntity dueSubscription = subscription(11, 7, 2);
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(now);
        when(userSubscriptionRepository.findDueForExpiration(now, 300)).thenReturn(List.of(dueSubscription));
        when(userSubscriptionRepository.expireDueByUser(7, now, clock.instant().getEpochSecond())).thenReturn(1);
        when(userSubscriptionRepository.hasActiveUpgradedSubscription(7, now)).thenReturn(true);

        int expiredCount = subscriptionLifecycleService.expireDueSubscriptions(300);

        assertThat(expiredCount).isOne();
        verify(userSubscriptionRepository).hasActiveUpgradedSubscription(7, now);
    }

    @Test
    void resetDueSubscriptionsAdvancesAcrossElapsedPeriodsBeforeResettingQuota() {
        long now = 1_000L;
        UserSubscriptionEntity dueSubscription = subscription(11, 7, 2);
        dueSubscription.setAmountUsed(300L);
        dueSubscription.setLastResetTime(800L);
        dueSubscription.setNextResetTime(900L);
        dueSubscription.setEndTime(2_000L);
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setQuotaResetPeriod("custom");
        plan.setQuotaResetCustomSeconds(100L);
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(now);
        when(userSubscriptionRepository.findDueForReset(now, 300)).thenReturn(List.of(dueSubscription));
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userSubscriptionRepository.findDueForResetByIdForUpdate(11, now)).thenReturn(Optional.of(dueSubscription));

        int resetCount = subscriptionLifecycleService.resetDueSubscriptions(300);

        assertThat(resetCount).isOne();
        assertThat(dueSubscription.getAmountUsed()).isZero();
        assertThat(dueSubscription.getLastResetTime()).isEqualTo(1_000L);
        assertThat(dueSubscription.getNextResetTime()).isEqualTo(1_100L);
        verify(userSubscriptionRepository).update(dueSubscription);
    }

    @Test
    void cleanupPreConsumeRecordsUsesDatabaseTimestampAndRequestedRetention() {
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000_000L);
        when(preConsumeRecordRepository.deleteUpdatedBefore(999_900L)).thenReturn(3L);

        long deletedCount = subscriptionLifecycleService.cleanupPreConsumeRecords(100L);

        assertThat(deletedCount).isEqualTo(3L);
        verify(preConsumeRecordRepository).deleteUpdatedBefore(999_900L);
    }

    @Test
    void resetDueSubscriptionsDoesNotCountCandidateWhenConditionalLockMisses() {
        long now = 1_000L;
        UserSubscriptionEntity dueSubscription = subscription(11, 7, 2);
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(now);
        when(userSubscriptionRepository.findDueForReset(now, 300)).thenReturn(List.of(dueSubscription));
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userSubscriptionRepository.findDueForResetByIdForUpdate(11, now)).thenReturn(Optional.empty());

        int resetCount = subscriptionLifecycleService.resetDueSubscriptions(300);

        assertThat(resetCount).isZero();
    }

    private UserSubscriptionEntity subscription(Integer id, Integer userId, Integer planId) {
        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setId(id);
        subscription.setUserId(userId);
        subscription.setPlanId(planId);
        subscription.setStatus("active");
        subscription.setEndTime(1_000L);
        subscription.setUpgradeGroup("");
        subscription.setDowngradeGroup("");
        subscription.setPrevUserGroup("");
        return subscription;
    }
}
