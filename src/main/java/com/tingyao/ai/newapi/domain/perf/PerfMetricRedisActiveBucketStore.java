package com.tingyao.ai.newapi.domain.perf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 维护并读取跨节点共享的 Redis 活动性能桶。 */
@Component
public class PerfMetricRedisActiveBucketStore {

    private static final Logger log = LoggerFactory.getLogger(PerfMetricRedisActiveBucketStore.class);
    private static final Duration ACTIVE_BUCKET_TTL = Duration.ofHours(1);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public PerfMetricRedisActiveBucketStore(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    /** 按 Go 字段结构写入活动桶，并维护当前桶索引。 */
    public void record(PerfBucketKey key, RelayPerformanceSample sample, boolean hasTtft) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null || key == null || sample == null) {
            return;
        }
        String redisKey = redisKey(key);
        try {
            increment(redisTemplate, redisKey, "req", 1L);
            if (sample.isSuccess()) {
                increment(redisTemplate, redisKey, "ok", 1L);
            }
            if (sample.getTotalLatencyMs() > 0L) {
                increment(redisTemplate, redisKey, "lat", sample.getTotalLatencyMs());
            }
            if (hasTtft && sample.getTtftMs() >= 0L) {
                increment(redisTemplate, redisKey, "ttft", sample.getTtftMs());
                increment(redisTemplate, redisKey, "ttft_n", 1L);
            }
            if (sample.getOutputTokens() > 0L && sample.getGenerationMs() > 0L) {
                increment(redisTemplate, redisKey, "out", sample.getOutputTokens());
                increment(redisTemplate, redisKey, "gen_ms", sample.getGenerationMs());
            }
            redisTemplate.expire(redisKey, ACTIVE_BUCKET_TTL);
            // 索引用于发现当前桶内各模型和分组的 Hash。
            String indexKey = activeIndexKey(key.getBucketTs());
            redisTemplate.opsForSet().add(indexKey, redisKey);
            redisTemplate.expire(indexKey, ACTIVE_BUCKET_TTL);
        } catch (RuntimeException exception) {
            log.debug("Failed to write Redis perf active bucket, key={}, reason={}", redisKey, exception.getMessage());
        }
    }

    /**
     * 读取跨节点活动桶；无法作为权威源时返回空，查询侧必须回退本地桶。
     */
    public Optional<Map<PerfBucketKey, PerfCounterSnapshot>> loadActiveBuckets(long bucketTs) {
        return loadActiveBuckets(bucketTs, null, null);
    }

    /** 单模型查询只读取匹配的活动 Hash，避免无关节点拖慢请求。 */
    public Optional<Map<PerfBucketKey, PerfCounterSnapshot>> loadActiveBuckets(long bucketTs,
                                                                                String modelName,
                                                                                String group) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return Optional.empty();
        }
        String indexKey = activeIndexKey(bucketTs);
        try {
            Set<String> redisKeys = redisTemplate.opsForSet().members(indexKey);
            Map<PerfBucketKey, PerfCounterSnapshot> snapshots = new LinkedHashMap<>();
            if (redisKeys == null || redisKeys.isEmpty()) {
                return Optional.empty();
            }
            for (String redisKey : redisKeys) {
                PerfBucketKey bucketKey = parseRedisKey(redisKey);
                if (bucketKey == null || bucketKey.getBucketTs() != bucketTs) {
                    continue;
                }
                if (modelName != null && !modelName.equals(bucketKey.getModelName())) {
                    continue;
                }
                if (group != null && !group.equals(bucketKey.getGroup())) {
                    continue;
                }
                Map<Object, Object> values = redisTemplate.opsForHash().entries(redisKey);
                PerfCounterSnapshot snapshot = toSnapshot(values);
                if (snapshot.getRequestCount() > 0L) {
                    snapshots.put(bucketKey, snapshot);
                }
            }
            return snapshots.isEmpty() ? Optional.empty() : Optional.of(snapshots);
        } catch (RuntimeException exception) {
            log.debug("Failed to read Redis perf active buckets, indexKey={}, reason={}",
                    indexKey, exception.getMessage());
            return Optional.empty();
        }
    }

    private void increment(StringRedisTemplate redisTemplate, String redisKey, String field, long delta) {
        if (delta == 0L) {
            return;
        }
        redisTemplate.opsForHash().increment(redisKey, field, delta);
    }

    private String redisKey(PerfBucketKey key) {
        return "perf:" + key.getModelName() + ':' + key.getGroup() + ':' + key.getBucketTs();
    }

    private String activeIndexKey(long bucketTs) {
        return "perf:active:" + bucketTs;
    }

    /** 从右侧解析 group 与桶时间，兼容模型名中的冒号。 */
    private PerfBucketKey parseRedisKey(String redisKey) {
        if (redisKey == null || !redisKey.startsWith("perf:")) {
            return null;
        }
        int bucketSeparator = redisKey.lastIndexOf(':');
        int groupSeparator = bucketSeparator <= 5 ? -1 : redisKey.lastIndexOf(':', bucketSeparator - 1);
        if (groupSeparator <= 5 || bucketSeparator <= groupSeparator + 1) {
            return null;
        }
        try {
            String modelName = redisKey.substring(5, groupSeparator);
            String group = redisKey.substring(groupSeparator + 1, bucketSeparator);
            long bucketTs = Long.parseLong(redisKey.substring(bucketSeparator + 1));
            return new PerfBucketKey(modelName, group, bucketTs);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** 将 Go 字段名转换为本地不可变快照。 */
    private PerfCounterSnapshot toSnapshot(Map<Object, Object> values) {
        Map<Object, Object> safeValues = values == null ? Map.of() : values;
        return new PerfCounterSnapshot(
                readLong(safeValues, "req"),
                readLong(safeValues, "ok"),
                readLong(safeValues, "lat"),
                readLong(safeValues, "ttft"),
                readLong(safeValues, "ttft_n"),
                readLong(safeValues, "out"),
                readLong(safeValues, "gen_ms"));
    }

    private long readLong(Map<Object, Object> values, String field) {
        Object value = values.get(field);
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }
}
