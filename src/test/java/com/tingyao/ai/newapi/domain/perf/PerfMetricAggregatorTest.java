package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * PerfMetricAggregator 单元测试
 * 覆盖 record 累加、drainCompletedBuckets 只回收已完成桶、rollback 与超龄空桶清理
 */
class PerfMetricAggregatorTest {

    /** 固定当前时间：2026-01-01 05:00:30 UTC，让 hour 桶起点为 05:00:00 且当前时刻在桶内 */
    private static final long FIXED_NOW_SECONDS = 1767243630L;

    /** 当前桶起点 05:00:00 UTC */
    private static final long CURRENT_BUCKET_START = 1767243600L;

    /** 前一个桶起点 04:00:00 UTC */
    private static final long PAST_BUCKET_START = 1767240000L;

    private NewApiProperties newApiProperties;
    private Clock clock;
    private PerfMetricAggregator aggregator;

    @BeforeEach
    void setUp() {
        newApiProperties = new NewApiProperties();
        newApiProperties.getPerfMetrics().setEnabled(true);
        newApiProperties.getPerfMetrics().setBucketTime("hour");
        clock = Clock.fixed(Instant.ofEpochSecond(FIXED_NOW_SECONDS), ZoneOffset.UTC);
        aggregator = new PerfMetricAggregator(newApiProperties, clock);
    }

    @Test
    void record_accumulatesIntoSameBucket() {
        RelayPerformanceSample first = buildSample(FIXED_NOW_SECONDS - 3600L, true, 100L, 20L, 80L, 10L);
        RelayPerformanceSample second = buildSample(FIXED_NOW_SECONDS - 3500L, true, 200L, 40L, 160L, 30L);

        aggregator.record(first, true);
        aggregator.record(second, true);

        Map<PerfBucketKey, PerfCounterSnapshot> snapshots = aggregator.snapshotAll();
        assertThat(snapshots).hasSize(1);
        PerfCounterSnapshot snapshot = snapshots.values().iterator().next();
        assertThat(snapshot.getRequestCount()).isEqualTo(2L);
        assertThat(snapshot.getSuccessCount()).isEqualTo(2L);
        assertThat(snapshot.getTotalLatencyMs()).isEqualTo(300L);
        assertThat(snapshot.getTtftSumMs()).isEqualTo(60L);
        assertThat(snapshot.getTtftCount()).isEqualTo(2L);
        assertThat(snapshot.getOutputTokens()).isEqualTo(40L);
        assertThat(snapshot.getGenerationMs()).isEqualTo(240L);
    }

    @Test
    void record_writesRedisActiveBucketWhenStoreAvailable() {
        PerfMetricRedisActiveBucketStore redisStore = mock(PerfMetricRedisActiveBucketStore.class);
        aggregator = new PerfMetricAggregator(newApiProperties, clock, redisStore);
        RelayPerformanceSample sample = buildSample(FIXED_NOW_SECONDS - 30L, true, 100L, 20L, 80L, 10L);

        aggregator.record(sample, true);

        verify(redisStore).record(any(PerfBucketKey.class), eq(sample), eq(true));
    }

    @Test
    void record_ignoresWhenDisabled() {
        newApiProperties.getPerfMetrics().setEnabled(false);
        RelayPerformanceSample sample = buildSample(FIXED_NOW_SECONDS - 100L, true, 100L, 20L, 80L, 10L);

        aggregator.record(sample, true);

        assertThat(aggregator.snapshotAll()).isEmpty();
    }

    @Test
    void record_ignoresBlankModel() {
        RelayPerformanceSample blank = RelayPerformanceSample.builder()
                .modelName("")
                .group("default")
                .timestampSeconds(FIXED_NOW_SECONDS - 100L)
                .success(true)
                .totalLatencyMs(100L)
                .build();

        aggregator.record(blank, false);

        assertThat(aggregator.snapshotAll()).isEmpty();
    }

    @Test
    void drainCompletedBuckets_returnsOnlyCompleted() {
        RelayPerformanceSample past = buildSample(FIXED_NOW_SECONDS - 3600L, true, 100L, 10L, 90L, 5L);
        RelayPerformanceSample current = buildSample(FIXED_NOW_SECONDS - 30L, true, 200L, 20L, 180L, 8L);

        aggregator.record(past, true);
        aggregator.record(current, true);

        List<PerfMetricAggregator.DrainedBucket> drained = aggregator.drainCompletedBuckets();

        assertThat(drained).hasSize(1);
        PerfMetricAggregator.DrainedBucket drainedBucket = drained.get(0);
        assertThat(drainedBucket.getKey().getBucketTs()).isEqualTo(PAST_BUCKET_START);
        assertThat(drainedBucket.getSnapshot().getRequestCount()).isEqualTo(1L);

        // 当前桶保留，历史桶被抽干为 0
        Map<PerfBucketKey, PerfCounterSnapshot> remaining = aggregator.snapshotAll();
        long currentBucketRequests = remaining.entrySet().stream()
                .filter(entry -> entry.getKey().getBucketTs() == CURRENT_BUCKET_START)
                .mapToLong(entry -> entry.getValue().getRequestCount())
                .sum();
        assertThat(currentBucketRequests).isEqualTo(1L);
    }

    @Test
    void drainCompletedBuckets_rollbackRestoresCounters() {
        RelayPerformanceSample past = buildSample(FIXED_NOW_SECONDS - 3600L, true, 150L, 15L, 135L, 6L);
        aggregator.record(past, true);

        List<PerfMetricAggregator.DrainedBucket> drained = aggregator.drainCompletedBuckets();
        assertThat(drained).hasSize(1);
        drained.get(0).rollback();

        Map<PerfBucketKey, PerfCounterSnapshot> snapshots = aggregator.snapshotAll();
        PerfCounterSnapshot restored = snapshots.get(drained.get(0).getKey());
        assertThat(restored).isNotNull();
        assertThat(restored.getRequestCount()).isEqualTo(1L);
        assertThat(restored.getTotalLatencyMs()).isEqualTo(150L);
        assertThat(restored.getTtftSumMs()).isEqualTo(15L);
    }

    @Test
    void drainCompletedBuckets_removesExpiredEmptyBucket() {
        // 桶时间：26 小时之前，drain 后仍是空桶 → 被清理
        long expiredBucketTs = PerfBucketTimeStrategy.alignBucketStart(FIXED_NOW_SECONDS - 26L * 3600L, 3600L);
        aggregator.rollback(new PerfBucketKey("gpt-4o", "default", expiredBucketTs),
                new PerfCounterSnapshot(0L, 0L, 0L, 0L, 0L, 0L, 0L));

        List<PerfMetricAggregator.DrainedBucket> drained = aggregator.drainCompletedBuckets();

        assertThat(drained).isEmpty();
        assertThat(aggregator.snapshotAll()).doesNotContainKey(new PerfBucketKey("gpt-4o", "default", expiredBucketTs));
    }

    private RelayPerformanceSample buildSample(long timestampSeconds,
                                               boolean success,
                                               long totalLatencyMs,
                                               long ttftMs,
                                               long generationMs,
                                               long outputTokens) {
        return RelayPerformanceSample.builder()
                .modelName("gpt-4o")
                .group("default")
                .timestampSeconds(timestampSeconds)
                .success(success)
                .totalLatencyMs(totalLatencyMs)
                .ttftMs(ttftMs)
                .generationMs(generationMs)
                .outputTokens(outputTokens)
                .build();
    }
}
