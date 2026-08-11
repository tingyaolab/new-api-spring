package com.tingyao.ai.newapi.domain.subscription.schedule;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/** 统一计算订阅有效期与额度重置时间。 */
@Component
public class SubscriptionScheduleCalculator {

    public long calculateEndTime(long startTimestamp, SubscriptionPlanEntity plan) {
        int durationValue = defaultInt(plan.getDurationValue());
        String durationUnit = plan.getDurationUnit() == null ? "" : plan.getDurationUnit();
        if (durationValue <= 0 && !"custom".equals(durationUnit)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "duration_value must be > 0");
        }
        Instant startInstant = Instant.ofEpochSecond(startTimestamp);
        try {
            // 年月周期保持本地日历语义，日小时周期保持精确秒数语义。
            return switch (durationUnit) {
                case "year" -> localTime(startInstant).plusYears(durationValue).toEpochSecond();
                case "month" -> localTime(startInstant).plusMonths(durationValue).toEpochSecond();
                case "day" -> startInstant.plusSeconds(Math.multiplyExact(durationValue, 86400L)).getEpochSecond();
                case "hour" -> startInstant.plusSeconds(Math.multiplyExact(durationValue, 3600L)).getEpochSecond();
                case "custom" -> calculateCustomEndTime(startInstant, plan.getCustomSeconds());
                default -> throw new BusinessException(
                        ErrorCode.BUSINESS_ERROR, "invalid duration_unit: " + durationUnit);
            };
        } catch (ArithmeticException exception) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "subscription duration is out of range");
        }
    }

    public long calculateNextResetTime(long baseTimestamp,
                                       long endTimestamp,
                                       SubscriptionPlanEntity plan) {
        String resetPeriod = normalizeResetPeriod(plan.getQuotaResetPeriod());
        if ("never".equals(resetPeriod)) {
            return 0L;
        }
        Instant baseInstant = Instant.ofEpochSecond(baseTimestamp);
        ZonedDateTime localTime = localTime(baseInstant);
        long nextResetTime;
        switch (resetPeriod) {
            // 日周月周期均对齐到本地自然周期的起点。
            case "daily" -> nextResetTime = localTime.toLocalDate()
                    .plusDays(1).atStartOfDay(localTime.getZone()).toEpochSecond();
            case "weekly" -> {
                LocalDate nextMonday = localTime.toLocalDate()
                        .with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                nextResetTime = nextMonday.atStartOfDay(localTime.getZone()).toEpochSecond();
            }
            case "monthly" -> nextResetTime = localTime.toLocalDate()
                    .withDayOfMonth(1).plusMonths(1).atStartOfDay(localTime.getZone()).toEpochSecond();
            case "custom" -> {
                long customSeconds = defaultLong(plan.getQuotaResetCustomSeconds());
                // 非正自定义周期按 Go 视为不参与额度重置。
                nextResetTime = customSeconds <= 0 ? 0L : baseInstant.plusSeconds(customSeconds).getEpochSecond();
            }
            default -> nextResetTime = 0L;
        }
        // 到期后的重置没有意义，必须清空下次重置时间。
        return nextResetTime > endTimestamp ? 0L : nextResetTime;
    }

    private long calculateCustomEndTime(Instant startInstant, Long customSeconds) {
        if (customSeconds == null || customSeconds <= 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "custom_seconds must be > 0");
        }
        return startInstant.plusSeconds(customSeconds).getEpochSecond();
    }

    private String normalizeResetPeriod(String period) {
        String normalizedPeriod = period == null ? "" : period.trim();
        if ("daily".equals(normalizedPeriod)
                || "weekly".equals(normalizedPeriod)
                || "monthly".equals(normalizedPeriod)
                || "custom".equals(normalizedPeriod)) {
            return normalizedPeriod;
        }
        return "never";
    }

    private ZonedDateTime localTime(Instant instant) {
        return instant.atZone(ZoneId.systemDefault());
    }

    private int defaultInt(Integer value) {
        return value == null ? 0 : value;
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }
}
