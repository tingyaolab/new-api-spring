package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.entity.PerfMetricEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.repository.PerfMetricRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PerfMetricFlushService 单元测试
 * 覆盖 upsert 正常路径、upsertIncrement 失败回滚、retentionDays 清理
 */
class PerfMetricFlushServiceTest {

    private static final long FIXED_NOW_SECONDS = 1767243600L;

    private PerfMetricAggregator perfMetricAggregator;
    private PerfMetricRepository perfMetricRepository;
    private NewApiProperties newApiProperties;
    private Clock clock;
    private PerfMetricFlushService flushService;

    @BeforeEach
    void setUp() {
        perfMetricAggregator = mock(PerfMetricAggregator.class);
        perfMetricRepository = mock(PerfMetricRepository.class);
        newApiProperties = new NewApiProperties();
        clock = Clock.fixed(Instant.ofEpochSecond(FIXED_NOW_SECONDS), ZoneOffset.UTC);
        flushService = new PerfMetricFlushService(perfMetricAggregator, perfMetricRepository, newApiProperties, clock);
    }

    @Test
    void flushCompletedBuckets_upsertsAndCleansEmptyBucket() {
        when(perfMetricRepository.isPersistenceAvailable()).thenReturn(true);
        PerfBucketKey key = new PerfBucketKey("gpt-4o", "default", FIXED_NOW_SECONDS - 3600L);
        PerfCounterSnapshot snapshot = new PerfCounterSnapshot(3L, 3L, 900L, 60L, 3L, 24L, 840L);
        PerfMetricAggregator.DrainedBucket drainedBucket = mock(PerfMetricAggregator.DrainedBucket.class);
        when(drainedBucket.getKey()).thenReturn(key);
        when(drainedBucket.getSnapshot()).thenReturn(snapshot);
        when(perfMetricAggregator.drainCompletedBuckets()).thenReturn(List.of(drainedBucket));
        when(perfMetricRepository.upsertIncrement(any(PerfMetricEntity.class))).thenReturn(1);

        flushService.flushCompletedBuckets();

        ArgumentCaptor<PerfMetricEntity> entityCaptor = ArgumentCaptor.forClass(PerfMetricEntity.class);
        verify(perfMetricRepository).upsertIncrement(entityCaptor.capture());
        PerfMetricEntity captured = entityCaptor.getValue();
        assertThat(captured.getModelName()).isEqualTo("gpt-4o");
        assertThat(captured.getGroup()).isEqualTo("default");
        assertThat(captured.getBucketTs()).isEqualTo(FIXED_NOW_SECONDS - 3600L);
        assertThat(captured.getRequestCount()).isEqualTo(3L);
        assertThat(captured.getSuccessCount()).isEqualTo(3L);
        assertThat(captured.getTotalLatencyMs()).isEqualTo(900L);
        assertThat(captured.getTtftSumMs()).isEqualTo(60L);
        assertThat(captured.getTtftCount()).isEqualTo(3L);
        assertThat(captured.getOutputTokens()).isEqualTo(24L);
        assertThat(captured.getGenerationMs()).isEqualTo(840L);
        verify(perfMetricAggregator).deleteExpiredEmptyBucketIfNeeded(key);
        verify(drainedBucket, never()).rollback();
    }

    @Test
    void flushCompletedBuckets_rollbackWhenUpsertReturnsNegative() {
        when(perfMetricRepository.isPersistenceAvailable()).thenReturn(true);
        PerfMetricAggregator.DrainedBucket drainedBucket = mock(PerfMetricAggregator.DrainedBucket.class);
        when(drainedBucket.getKey()).thenReturn(new PerfBucketKey("gpt-4o", "default", FIXED_NOW_SECONDS - 3600L));
        when(drainedBucket.getSnapshot()).thenReturn(new PerfCounterSnapshot(1L, 1L, 100L, 0L, 0L, 5L, 100L));
        when(perfMetricAggregator.drainCompletedBuckets()).thenReturn(List.of(drainedBucket));
        when(perfMetricRepository.upsertIncrement(any(PerfMetricEntity.class))).thenReturn(-1);

        flushService.flushCompletedBuckets();

        verify(drainedBucket, times(1)).rollback();
        verify(perfMetricAggregator, never()).deleteExpiredEmptyBucketIfNeeded(any());
    }

    @Test
    void flushCompletedBuckets_rollbackWhenUpsertThrows() {
        when(perfMetricRepository.isPersistenceAvailable()).thenReturn(true);
        PerfMetricAggregator.DrainedBucket drainedBucket = mock(PerfMetricAggregator.DrainedBucket.class);
        when(drainedBucket.getKey()).thenReturn(new PerfBucketKey("gpt-4o", "default", FIXED_NOW_SECONDS - 3600L));
        when(drainedBucket.getSnapshot()).thenReturn(new PerfCounterSnapshot(1L, 1L, 100L, 0L, 0L, 5L, 100L));
        when(perfMetricAggregator.drainCompletedBuckets()).thenReturn(List.of(drainedBucket));
        when(perfMetricRepository.upsertIncrement(any(PerfMetricEntity.class)))
                .thenThrow(new IllegalStateException("db down"));

        flushService.flushCompletedBuckets();

        verify(drainedBucket, times(1)).rollback();
    }

    @Test
    void flushCompletedBuckets_skipsWhenPersistenceUnavailable() {
        when(perfMetricRepository.isPersistenceAvailable()).thenReturn(false);

        flushService.flushCompletedBuckets();

        verify(perfMetricAggregator, never()).drainCompletedBuckets();
        verify(perfMetricRepository, never()).upsertIncrement(any());
    }

    @Test
    void cleanupExpiredMetrics_deletesBeforeCutoff() {
        newApiProperties.getPerfMetrics().setRetentionDays(7);

        flushService.cleanupExpiredMetrics();

        long expectedCutoff = FIXED_NOW_SECONDS - 7L * 24L * 3600L;
        verify(perfMetricRepository).deletePerfMetricsBefore(eq(expectedCutoff));
    }

    @Test
    void cleanupExpiredMetrics_skipsWhenRetentionZero() {
        newApiProperties.getPerfMetrics().setRetentionDays(0);

        flushService.cleanupExpiredMetrics();

        verify(perfMetricRepository, never()).deletePerfMetricsBefore(anyLong());
    }
}
