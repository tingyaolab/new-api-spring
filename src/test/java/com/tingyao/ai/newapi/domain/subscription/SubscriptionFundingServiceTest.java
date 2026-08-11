package com.tingyao.ai.newapi.domain.subscription;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPreConsumeRecordEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPreConsumeRecordRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionFundingServiceTest {

    private final UserSubscriptionRepository userSubscriptionRepository = mock(UserSubscriptionRepository.class);
    private final SubscriptionPreConsumeRecordRepository recordRepository = mock(SubscriptionPreConsumeRecordRepository.class);
    private final SubscriptionPlanRepository planRepository = mock(SubscriptionPlanRepository.class);
    private final Clock clock = Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC);
    private final SubscriptionFundingService subscriptionFundingService = new SubscriptionFundingService(
            userSubscriptionRepository,
            recordRepository,
            planRepository,
            clock
    );

    @Test
    void preConsumeReservesFirstEnoughActiveSubscription() {
        UserSubscriptionEntity subscription = subscription(10, 2, 1000, 100);
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setId(2);
        plan.setTitle("Pro");

        when(recordRepository.findByRequestIdForUpdate("req-1")).thenReturn(Optional.empty());
        when(userSubscriptionRepository.findActiveForUpdate(1, 1000)).thenReturn(List.of(subscription));
        when(userSubscriptionRepository.reserveAmount(10, 50, 1000)).thenReturn(true);
        when(planRepository.findById(2)).thenReturn(Optional.of(plan));

        SubscriptionPreConsumeResult result = subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 50);

        assertThat(result.getUserSubscriptionId()).isEqualTo(10);
        assertThat(result.getPreConsumed()).isEqualTo(50);
        assertThat(result.getAmountUsedAfter()).isEqualTo(150);
        assertThat(result.getPlanTitle()).isEqualTo("Pro");
        verify(recordRepository).insert(any(SubscriptionPreConsumeRecordEntity.class));
    }

    @Test
    void preConsumeRejectsWhenNoActiveSubscription() {
        when(recordRepository.findByRequestIdForUpdate("req-1")).thenReturn(Optional.empty());
        when(userSubscriptionRepository.findActiveForUpdate(1, 1000)).thenReturn(List.of());

        assertThatThrownBy(() -> subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 50))
                .isInstanceOf(BusinessException.class)
                .hasMessage("No active subscription");

        verify(userSubscriptionRepository, never()).reserveAmount(eq(10), anyLong(), anyLong());
        verify(recordRepository, never()).insert(any(SubscriptionPreConsumeRecordEntity.class));
    }

    @Test
    void preConsumeReturnsExistingConsumedRecordWithoutDoubleReserve() {
        SubscriptionPreConsumeRecordEntity record = record("req-1", 10, 50, "consumed");
        UserSubscriptionEntity subscription = subscription(10, 2, 1000, 150);

        when(recordRepository.findByRequestIdForUpdate("req-1")).thenReturn(Optional.of(record));
        when(userSubscriptionRepository.findById(10)).thenReturn(Optional.of(subscription));

        SubscriptionPreConsumeResult result = subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 50);

        assertThat(result.getUserSubscriptionId()).isEqualTo(10);
        assertThat(result.getPreConsumed()).isEqualTo(50);
        assertThat(result.getAmountUsedAfter()).isEqualTo(150);
        verify(userSubscriptionRepository, never()).reserveAmount(eq(10), anyLong(), anyLong());
        verify(recordRepository, never()).insert(any(SubscriptionPreConsumeRecordEntity.class));
    }

    @Test
    void refundIsIdempotentWhenRecordAlreadyRefunded() {
        SubscriptionPreConsumeRecordEntity record = record("req-1", 10, 50, "refunded");
        when(recordRepository.findByRequestIdForUpdate("req-1")).thenReturn(Optional.of(record));

        subscriptionFundingService.refundSubscriptionPreConsume("req-1");

        verify(userSubscriptionRepository, never()).adjustAmount(eq(10), anyLong(), anyLong());
        verify(recordRepository, never()).markRefunded(eq(1), anyLong());
    }

    @Test
    void refundedRecordCannotBePreConsumedAgain() {
        SubscriptionPreConsumeRecordEntity record = record("req-1", 10, 50, "refunded");
        when(recordRepository.findByRequestIdForUpdate("req-1")).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 50))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already refunded");
    }

    private UserSubscriptionEntity subscription(Integer id, Integer planId, long amountTotal, long amountUsed) {
        UserSubscriptionEntity subscription = new UserSubscriptionEntity();
        subscription.setId(id);
        subscription.setPlanId(planId);
        subscription.setAmountTotal(amountTotal);
        subscription.setAmountUsed(amountUsed);
        return subscription;
    }

    private SubscriptionPreConsumeRecordEntity record(String requestId,
                                                     Integer userSubscriptionId,
                                                     long preConsumed,
                                                     String status) {
        SubscriptionPreConsumeRecordEntity record = new SubscriptionPreConsumeRecordEntity();
        record.setId(1);
        record.setRequestId(requestId);
        record.setUserSubscriptionId(userSubscriptionId);
        record.setPreConsumed(preConsumed);
        record.setStatus(status);
        return record;
    }
}
