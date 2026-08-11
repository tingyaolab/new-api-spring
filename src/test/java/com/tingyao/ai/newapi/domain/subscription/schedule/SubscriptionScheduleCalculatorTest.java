package com.tingyao.ai.newapi.domain.subscription.schedule;

import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionScheduleCalculatorTest {

    private final SubscriptionScheduleCalculator subscriptionScheduleCalculator = new SubscriptionScheduleCalculator();

    @Test
    void calculateNextResetTimeUsesNextMondayAtLocalMidnight() {
        long base = ZonedDateTime.of(2026, 7, 24, 18, 0, 0, 0, ZoneId.systemDefault()).toEpochSecond();
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setQuotaResetPeriod("weekly");

        long nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(base, base + 30L * 86400L, plan);

        long expected = ZonedDateTime.of(2026, 7, 27, 0, 0, 0, 0, ZoneId.systemDefault()).toEpochSecond();
        assertThat(nextResetTime).isEqualTo(expected);
    }

    @Test
    void calculateNextResetTimeReturnsZeroWhenResetWouldExceedSubscriptionEnd() {
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        plan.setQuotaResetPeriod("custom");
        plan.setQuotaResetCustomSeconds(3600L);
        long base = Instant.parse("2026-07-24T08:00:00Z").getEpochSecond();

        long nextResetTime = subscriptionScheduleCalculator.calculateNextResetTime(base, base + 600L, plan);

        assertThat(nextResetTime).isZero();
    }
}
