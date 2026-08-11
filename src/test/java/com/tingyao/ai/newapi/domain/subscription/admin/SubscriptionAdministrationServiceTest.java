package com.tingyao.ai.newapi.domain.subscription.admin;

import com.tingyao.ai.newapi.common.error.BusinessException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionAdministrationServiceTest {

    private final PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
    private final SubscriptionPlanRepository subscriptionPlanRepository = mock(SubscriptionPlanRepository.class);
    private final UserSubscriptionRepository userSubscriptionRepository = mock(UserSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final SubscriptionActivationService subscriptionActivationService = mock(SubscriptionActivationService.class);
    private final SubscriptionScheduleCalculator subscriptionScheduleCalculator = mock(SubscriptionScheduleCalculator.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-24T08:00:00Z"), ZoneOffset.UTC);

    private SubscriptionAdministrationService subscriptionAdministrationService;

    @BeforeEach
    void setUp() {
        subscriptionAdministrationService = new SubscriptionAdministrationService(
                paymentComplianceService,
                subscriptionPlanRepository,
                userSubscriptionRepository,
                userRepository,
                subscriptionActivationService,
                subscriptionScheduleCalculator,
                clock);
        when(subscriptionPlanRepository.isPersistenceAvailable()).thenReturn(true);
        when(userSubscriptionRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
    }

    @Test
    void bindSubscriptionReusesActivationAndReturnsUpgradeMessage() {
        SubscriptionPlanEntity plan = plan(2, "vip");
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan));

        SubscriptionAdministrationResult result = subscriptionAdministrationService.bindSubscription(1, 2);

        assertThat(result.getMessage()).isEqualTo("用户分组将升级到 vip");
        verify(paymentComplianceService).requireConfirmed();
        verify(subscriptionActivationService).activate(1, plan, "admin");
    }

    @Test
    void resetUserSubscriptionsLocksRecordsAndAdvancesResetTime() {
        SubscriptionPlanEntity plan = plan(2, "");
        UserSubscriptionEntity subscription = subscription(10, 1, 2, "active", 500L, 10_000L);
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000L);
        when(userSubscriptionRepository.findActiveByUserAndPlanForUpdate(1, 2, 1_000L))
                .thenReturn(List.of(subscription));
        when(subscriptionScheduleCalculator.calculateNextResetTime(1_000L, 10_000L, plan)).thenReturn(2_000L);

        SubscriptionResetResult result = subscriptionAdministrationService.resetUserSubscriptionsByPlan(1, 2, true);

        assertThat(result.getMatchedCount()).isEqualTo(1);
        assertThat(result.getResetCount()).isEqualTo(1);
        assertThat(result.getUserCount()).isEqualTo(1);
        assertThat(subscription.getAmountUsed()).isZero();
        assertThat(subscription.getLastResetTime()).isEqualTo(1_000L);
        assertThat(subscription.getNextResetTime()).isEqualTo(2_000L);
        verify(userSubscriptionRepository).update(subscription);
    }

    @Test
    void resetUserSubscriptionsRejectsMissingActivePlanSubscription() {
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan(2, "")));
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000L);
        when(userSubscriptionRepository.findActiveByUserAndPlanForUpdate(1, 2, 1_000L)).thenReturn(List.of());

        assertThatThrownBy(() -> subscriptionAdministrationService.resetUserSubscriptionsByPlan(1, 2, false))
                .isInstanceOf(BusinessException.class)
                .hasMessage("该用户没有有效的此套餐订阅");
    }

    @Test
    void resetPlanSubscriptionsAllowsEmptyResult() {
        SubscriptionPlanEntity plan = plan(2, "");
        when(subscriptionPlanRepository.findById(2)).thenReturn(Optional.of(plan));
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000L);
        when(userSubscriptionRepository.findActiveByPlanForUpdate(2, 1_000L)).thenReturn(List.of());

        SubscriptionResetResult result = subscriptionAdministrationService.resetPlanSubscriptions(2, true);

        assertThat(result.getMatchedCount()).isZero();
        assertThat(result.getUserCount()).isZero();
        assertThat(result.isAdvanceResetTime()).isTrue();
    }

    @Test
    void invalidateSubscriptionDowngradesWhenNoOtherUpgradedSubscriptionExists() {
        UserSubscriptionEntity subscription = subscription(10, 1, 2, "active", 100L, 10_000L);
        subscription.setUpgradeGroup("vip");
        subscription.setPrevUserGroup("default");
        UserEntity user = new UserEntity();
        user.setId(1);
        user.setUserGroup("vip");
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000L);
        when(userSubscriptionRepository.findByIdForUpdate(10)).thenReturn(Optional.of(subscription));
        when(userSubscriptionRepository.hasOtherActiveUpgradedSubscription(1, 10, 1_000L)).thenReturn(false);
        when(userRepository.findById(1)).thenReturn(Optional.of(user));

        SubscriptionAdministrationResult result = subscriptionAdministrationService.invalidateUserSubscription(10);

        assertThat(subscription.getStatus()).isEqualTo("cancelled");
        assertThat(subscription.getEndTime()).isEqualTo(1_000L);
        assertThat(result.getMessage()).isEqualTo("用户分组将回退到 default");
        verify(userSubscriptionRepository).update(subscription);
        verify(userRepository).updateGroup(1, "default");
    }

    @Test
    void deleteSubscriptionKeepsGroupWhenAnotherUpgradedSubscriptionIsActive() {
        UserSubscriptionEntity subscription = subscription(10, 1, 2, "active", 100L, 10_000L);
        subscription.setUpgradeGroup("vip");
        subscription.setPrevUserGroup("default");
        when(userSubscriptionRepository.getDatabaseTimestamp()).thenReturn(1_000L);
        when(userSubscriptionRepository.findByIdForUpdate(10)).thenReturn(Optional.of(subscription));
        when(userSubscriptionRepository.hasOtherActiveUpgradedSubscription(1, 10, 1_000L)).thenReturn(true);

        SubscriptionAdministrationResult result = subscriptionAdministrationService.deleteUserSubscription(10);

        assertThat(result.getMessage()).isNull();
        verify(userSubscriptionRepository).deleteById(10);
        verify(userRepository, never()).updateGroup(1, "default");
    }

    private SubscriptionPlanEntity plan(Integer id, String upgradeGroup) {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(id);
        plan.setTitle("Professional");
        plan.setUpgradeGroup(upgradeGroup);
        return plan;
    }

    private UserSubscriptionEntity subscription(Integer id,
                                                Integer userId,
                                                Integer planId,
                                                String status,
                                                Long amountUsed,
                                                Long endTime) {
        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setId(id);
        subscription.setUserId(userId);
        subscription.setPlanId(planId);
        subscription.setStatus(status);
        subscription.setAmountUsed(amountUsed);
        subscription.setEndTime(endTime);
        subscription.setUpgradeGroup("");
        subscription.setDowngradeGroup("");
        subscription.setPrevUserGroup("");
        return subscription;
    }
}
