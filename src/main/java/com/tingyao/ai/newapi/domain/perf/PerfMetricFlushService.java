package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.entity.PerfMetricEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.repository.PerfMetricRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;

/**
 * 内存热桶落库执行器
 * 对应 Go pkg/perf_metrics/flush.go 中的 flushCompletedBuckets + cleanupExpiredMetrics
 * 单一职责：读 aggregator → upsert 到 DB → 失败回滚 → retention 清理
 */
@Service
public class PerfMetricFlushService {

    private static final Logger log = LoggerFactory.getLogger(PerfMetricFlushService.class);

    private final PerfMetricAggregator perfMetricAggregator;
    private final PerfMetricRepository perfMetricRepository;
    private final NewApiProperties newApiProperties;
    private final Clock clock;

    public PerfMetricFlushService(PerfMetricAggregator perfMetricAggregator,
                                  PerfMetricRepository perfMetricRepository,
                                  NewApiProperties newApiProperties,
                                  Clock clock) {
        this.perfMetricAggregator = perfMetricAggregator;
        this.perfMetricRepository = perfMetricRepository;
        this.newApiProperties = newApiProperties;
        this.clock = clock;
    }

    /**
     * 抽干已完成桶并批量落库
     */
    public void flushCompletedBuckets() {
        if (!perfMetricRepository.isPersistenceAvailable()) {
            return;
        }
        List<PerfMetricAggregator.DrainedBucket> drainedBuckets = perfMetricAggregator.drainCompletedBuckets();
        if (drainedBuckets.isEmpty()) {
            return;
        }
        for (PerfMetricAggregator.DrainedBucket drainedBucket : drainedBuckets) {
            upsertOne(drainedBucket);
        }
    }

    /**
     * 按 retentionDays 清理过期桶
     */
    public void cleanupExpiredMetrics() {
        int retentionDays = newApiProperties.getPerfMetrics().getRetentionDays();
        if (retentionDays <= 0) {
            return;
        }
        long cutoffTs = clock.instant().getEpochSecond() - retentionDays * 24L * 3600L;
        try {
            perfMetricRepository.deletePerfMetricsBefore(cutoffTs);
        } catch (RuntimeException exception) {
            log.warn("Perf metrics retention cleanup failed, cutoffTs={}, reason={}", cutoffTs, exception.getMessage());
        }
    }

    private void upsertOne(PerfMetricAggregator.DrainedBucket drainedBucket) {
        PerfBucketKey key = drainedBucket.getKey();
        PerfCounterSnapshot snapshot = drainedBucket.getSnapshot();
        PerfMetricEntity entity = toEntity(key, snapshot);
        try {
            int affected = perfMetricRepository.upsertIncrement(entity);
            if (affected < 0) {
                drainedBucket.rollback();
                return;
            }
            perfMetricAggregator.deleteExpiredEmptyBucketIfNeeded(key);
        } catch (RuntimeException exception) {
            drainedBucket.rollback();
            log.warn("Perf metric upsert failed, model={}, group={}, bucketTs={}, reason={}",
                    key.getModelName(),
                    key.getGroup(),
                    key.getBucketTs(),
                    exception.getMessage());
        }
    }

    private PerfMetricEntity toEntity(PerfBucketKey key, PerfCounterSnapshot snapshot) {
        PerfMetricEntity entity = new PerfMetricEntity();
        entity.setModelName(key.getModelName());
        entity.setGroup(key.getGroup());
        entity.setBucketTs(key.getBucketTs());
        entity.setRequestCount(snapshot.getRequestCount());
        entity.setSuccessCount(snapshot.getSuccessCount());
        entity.setTotalLatencyMs(snapshot.getTotalLatencyMs());
        entity.setTtftSumMs(snapshot.getTtftSumMs());
        entity.setTtftCount(snapshot.getTtftCount());
        entity.setOutputTokens(snapshot.getOutputTokens());
        entity.setGenerationMs(snapshot.getGenerationMs());
        return entity;
    }
}
