package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 性能采样内存聚合器
 * 对应 Go pkg/perf_metrics 的 hotBuckets sync.Map + Record + flushCompletedBuckets
 * 职责单一：仅负责按 (model + group + bucketTs) 聚合，不涉及持久化和调度
 */
@Component
public class PerfMetricAggregator {

    private static final Logger log = LoggerFactory.getLogger(PerfMetricAggregator.class);

    /** 24 小时秒数，用于清理超龄空桶 */
    private static final long EMPTY_BUCKET_TTL_SECONDS = 24L * 3600L;

    private final NewApiProperties newApiProperties;
    private final Clock clock;
    private final @Nullable PerfMetricRedisActiveBucketStore redisActiveBucketStore;

    /** 按桶键存储原子累加器 */
    private final ConcurrentHashMap<PerfBucketKey, PerfAtomicBucket> hotBuckets = new ConcurrentHashMap<>();

    PerfMetricAggregator(NewApiProperties newApiProperties, Clock clock) {
        this(newApiProperties, clock, null);
    }

    @Autowired
    public PerfMetricAggregator(NewApiProperties newApiProperties,
                                Clock clock,
                                PerfMetricRedisActiveBucketStore redisActiveBucketStore) {
        this.newApiProperties = newApiProperties;
        this.clock = clock;
        this.redisActiveBucketStore = redisActiveBucketStore;
    }

    /**
     * 记录采样，按 Go Record 保持一致
     */
    public void record(RelayPerformanceSample sample, boolean hasTtft) {
        if (!newApiProperties.getPerfMetrics().isEnabled()) {
            return;
        }
        if (sample == null || sample.getModelName() == null || sample.getModelName().isBlank()) {
            return;
        }

        String effectiveGroup = (sample.getGroup() == null || sample.getGroup().isBlank()) ? "default" : sample.getGroup();
        long timestampSeconds = sample.getTimestampSeconds() > 0 ? sample.getTimestampSeconds() : nowSeconds();
        long bucketTs = PerfBucketTimeStrategy.alignBucketStart(timestampSeconds, currentBucketSeconds());

        PerfBucketKey key = new PerfBucketKey(sample.getModelName(), effectiveGroup, bucketTs);
        PerfAtomicBucket bucket = hotBuckets.computeIfAbsent(key, ignored -> new PerfAtomicBucket());
        bucket.add(sample, hasTtft);
        if (redisActiveBucketStore != null) {
            redisActiveBucketStore.record(key, sample, hasTtft);
        }
    }

    /**
     * 抽干已完成的桶（bucketTs < 当前桶起点）
     * 返回快照列表交由调度器持久化，失败时通过 rollback 恢复计数
     */
    public List<DrainedBucket> drainCompletedBuckets() {
        long currentBucketStart = PerfBucketTimeStrategy.alignBucketStart(nowSeconds(), currentBucketSeconds());
        List<DrainedBucket> drained = new ArrayList<>();
        Iterator<Map.Entry<PerfBucketKey, PerfAtomicBucket>> iterator = hotBuckets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<PerfBucketKey, PerfAtomicBucket> entry = iterator.next();
            PerfBucketKey key = entry.getKey();
            if (key.getBucketTs() >= currentBucketStart) {
                continue;
            }

            PerfAtomicBucket bucket = entry.getValue();
            PerfCounterSnapshot snapshot = bucket.drain();
            if (snapshot.getRequestCount() == 0L) {
                deleteIfExpired(iterator, key);
                continue;
            }
            drained.add(new DrainedBucket(key, snapshot, bucket));
        }
        return drained;
    }

    /**
     * upsert 成功后清理超龄空桶
     */
    public void deleteExpiredEmptyBucketIfNeeded(PerfBucketKey key) {
        long ageCutoff = PerfBucketTimeStrategy.alignBucketStart(nowSeconds() - EMPTY_BUCKET_TTL_SECONDS, currentBucketSeconds());
        if (key.getBucketTs() >= ageCutoff) {
            return;
        }
        PerfAtomicBucket bucket = hotBuckets.get(key);
        if (bucket == null) {
            return;
        }
        PerfCounterSnapshot snap = bucket.snapshot();
        if (snap.getRequestCount() == 0L) {
            hotBuckets.remove(key, bucket);
        }
    }

    /**
     * upsert 失败回滚
     */
    public void rollback(PerfBucketKey key, PerfCounterSnapshot snapshot) {
        PerfAtomicBucket bucket = hotBuckets.computeIfAbsent(key, ignored -> new PerfAtomicBucket());
        bucket.addCounters(snapshot);
    }

    /**
     * 供查询侧读取内存热桶（合并到 DB 结果之上），保持只读语义
     */
    public Map<PerfBucketKey, PerfCounterSnapshot> snapshotAll() {
        Map<PerfBucketKey, PerfCounterSnapshot> snapshots = new java.util.HashMap<>(hotBuckets.size());
        for (Map.Entry<PerfBucketKey, PerfAtomicBucket> entry : hotBuckets.entrySet()) {
            snapshots.put(entry.getKey(), entry.getValue().snapshot());
        }
        return snapshots;
    }

    private void deleteIfExpired(Iterator<Map.Entry<PerfBucketKey, PerfAtomicBucket>> iterator, PerfBucketKey key) {
        long ageCutoff = PerfBucketTimeStrategy.alignBucketStart(nowSeconds() - EMPTY_BUCKET_TTL_SECONDS, currentBucketSeconds());
        if (key.getBucketTs() < ageCutoff) {
            iterator.remove();
        }
    }

    private long nowSeconds() {
        return clock.instant().getEpochSecond();
    }

    private long currentBucketSeconds() {
        return PerfBucketTimeStrategy.resolveBucketSeconds(newApiProperties.getPerfMetrics().getBucketTime());
    }

    /**
     * 已抽干的桶，包含 key + 快照 + 原子桶引用（供失败回滚）
     */
    public static final class DrainedBucket {

        private final PerfBucketKey key;
        private final PerfCounterSnapshot snapshot;
        private final PerfAtomicBucket bucketRef;

        DrainedBucket(PerfBucketKey key, PerfCounterSnapshot snapshot, PerfAtomicBucket bucketRef) {
            this.key = key;
            this.snapshot = snapshot;
            this.bucketRef = bucketRef;
        }

        public PerfBucketKey getKey() {
            return key;
        }

        public PerfCounterSnapshot getSnapshot() {
            return snapshot;
        }

        /**
         * 回滚接口，供调度器在 upsert 失败时使用
         */
        public void rollback() {
            bucketRef.addCounters(snapshot);
        }
    }
}
