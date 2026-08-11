package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.subscription.schedule.SubscriptionScheduleCalculator;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionActivationServiceTest {

    private final UserSubscriptionRepository subscriptionRepository = mock(UserSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-24T08:00:00Z"), ZoneOffset.UTC);
    private final SubscriptionActivationService activationService = new SubscriptionActivationService(
            subscriptionRepository, userRepository, new SubscriptionScheduleCalculator(), clock);

    @Test
    void activateAlwaysCreatesNewSnapshotAndUpgradesGroup() {
        SubscriptionPlanEntity plan = plan();
        plan.setUpgradeGroup("vip");
        plan.setDowngradeGroup(" default ");
        plan.setQuotaResetPeriod("custom");
        plan.setQuotaResetCustomSeconds(3600L);
        UserEntity user = new UserEntity();
        user.setId(1);
        user.setUserGroup("default");
        when(userRepository.findByIdForUpdate(1)).thenReturn(Optional.of(user));
        when(subscriptionRepository.countByUserAndPlan(1, 2)).thenReturn(0L);

        activationService.activate(1, plan, "order");

        ArgumentCaptor<UserSubscriptionEntity> captor = ArgumentCaptor.forClass(UserSubscriptionEntity.class);
        verify(subscriptionRepository).insert(captor.capture());
        UserSubscriptionEntity subscription = captor.getValue();
        assertThat(subscription.getStatus()).isEqualTo("active");
        assertThat(subscription.getSource()).isEqualTo("order");
        assertThat(subscription.getPrevUserGroup()).isEqualTo("default");
        assertThat(subscription.getUpgradeGroup()).isEqualTo("vip");
        assertThat(subscription.getDowngradeGroup()).isEqualTo("default");
        assertThat(subscription.getNextResetTime()).isEqualTo(clock.instant().getEpochSecond() + 3600L);
        verify(userRepository).updateGroup(1, "vip");
    }

    @Test
    void purchaseLimitCountsAllHistoricalSubscriptions() {
        SubscriptionPlanEntity plan = plan();
        plan.setMaxPurchasePerUser(1);
        when(subscriptionRepository.countByUserAndPlan(1, 2)).thenReturn(1L);

        assertThatThrownBy(() -> activationService.activate(1, plan, "balance"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("subscription.purchase_max");
    }

    private SubscriptionPlanEntity plan() {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setDurationUnit("custom");
        plan.setDurationValue(0);
        plan.setCustomSeconds(7200L);
        plan.setMaxPurchasePerUser(3);
        plan.setTotalAmount(1000L);
        plan.setUpgradeGroup("");
        plan.setDowngradeGroup("");
        plan.setQuotaResetPeriod("never");
        plan.setQuotaResetCustomSeconds(0L);
        plan.setAllowWalletOverflow(true);
        return plan;
    }
}
