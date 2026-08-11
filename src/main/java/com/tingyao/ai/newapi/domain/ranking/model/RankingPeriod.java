package com.tingyao.ai.newapi.domain.ranking.model;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;

import java.time.Duration;
import java.util.Map;

/** 排行榜周期及时间桶配置。 */
public class RankingPeriod {

    /** 缓存使用的标准周期 ID */
    private final String id;
    /** 当前周期持续时间 */
    private final Duration duration;
    /** 聚合时间桶秒数 */
    private final long bucketSize;
    /** 本地时间图表标签格式 */
    private final String labelPattern;

    private RankingPeriod(String id, Duration duration, long bucketSize, String labelPattern) {
        this.id = id;
        this.duration = duration;
        this.bucketSize = bucketSize;
        this.labelPattern = labelPattern;
    }

    public static RankingPeriod parse(String period) {
        // 空周期与 Go DefaultQuery 一致，统一按周榜处理。
        if (period == null || period.isEmpty() || "week".equals(period)) {
            return new RankingPeriod("week", Duration.ofDays(7), 86_400L, "MMM d");
        }
        if ("today".equals(period)) {
            return new RankingPeriod("today", Duration.ofDays(1), 3_600L, "HH:mm");
        }
        if ("month".equals(period)) {
            return new RankingPeriod("month", Duration.ofDays(30), 86_400L, "MMM d");
        }
        if ("year".equals(period)) {
            return new RankingPeriod("year", Duration.ofDays(365), 604_800L, "MMM d");
        }
        throw new I18nBusinessException(
                ErrorCode.INVALID_ARGUMENT,
                I18nMessageKeys.RANKING_PERIOD_INVALID,
                Map.of("Period", period)
        );
    }

    public String getId() {
        return id;
    }

    public Duration getDuration() {
        return duration;
    }

    public long getBucketSize() {
        return bucketSize;
    }

    public String getLabelPattern() {
        return labelPattern;
    }
}
