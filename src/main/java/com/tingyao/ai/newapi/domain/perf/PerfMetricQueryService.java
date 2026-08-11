package com.tingyao.ai.newapi.domain.perf;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.perf.calculation.PerfMetricCounter;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricSummaryBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.repository.PerfMetricRepository;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricGroupView;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricSeriesPointView;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricsView;
import com.tingyao.ai.newapi.web.dto.perf.PerfModelSummaryView;
import com.tingyao.ai.newapi.web.dto.perf.PerfSummaryAllView;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class PerfMetricQueryService {

    private static final int DEFAULT_HOURS = 24;
    private static final int MAX_HOURS = 24 * 30;

    /** 前端缓存用的 Go 固定 schema 标记 */
    private static final String SERIES_SCHEMA = "dbcd0a3c01b55203";

    private final PerfMetricRepository perfMetricRepository;
    private final PerfMetricAggregator perfMetricAggregator;
    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final PerfMetricRedisActiveBucketStore redisActiveBucketStore;
    private final NewApiProperties newApiProperties;
    private final Clock clock;

    public PerfMetricQueryService(PerfMetricRepository perfMetricRepository,
                                  PerfMetricAggregator perfMetricAggregator,
                                  OptionService optionService,
                                  ObjectMapper objectMapper,
                                  PerfMetricRedisActiveBucketStore redisActiveBucketStore,
                                  NewApiProperties newApiProperties,
                                  Clock clock) {
        this.perfMetricRepository = perfMetricRepository;
        this.perfMetricAggregator = perfMetricAggregator;
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.redisActiveBucketStore = redisActiveBucketStore;
        this.newApiProperties = newApiProperties;
        this.clock = clock;
    }

    /** 查询全部模型的性能汇总。 */
    public PerfSummaryAllView querySummary(Integer hours) {
        ensurePersistenceAvailable();
        int normalizedHours = normalizeHours(hours);
        long endTs = nowSeconds();
        long startTs = endTs - normalizedHours * 3600L;
        long activeBucketTs = activeBucketStart(endTs);
        List<String> allowedGroups = loadActiveGroups();
        List<PerfMetricSummaryBucketRow> rows = perfMetricRepository.listSummaryBuckets(startTs, endTs, allowedGroups);
        Map<PerfBucketKey, PerfCounterSnapshot> localSnapshots = perfMetricAggregator.snapshotAll();
        Optional<Map<PerfBucketKey, PerfCounterSnapshot>> redisSnapshots =
                redisActiveBucketStore.loadActiveBuckets(activeBucketTs);
        return buildSummary(rows, startTs, endTs, activeBucketTs, allowedGroups, localSnapshots, redisSnapshots);
    }

    /** 查询单个模型的分组性能明细。 */
    public PerfMetricsView queryMetrics(String modelName, String group, Integer hours) {
        ensurePersistenceAvailable();
        String normalizedModel = normalizeModel(modelName);
        String normalizedGroup = normalizeGroup(group);
        int normalizedHours = normalizeHours(hours);
        long endTs = nowSeconds();
        long startTs = endTs - normalizedHours * 3600L;
        long activeBucketTs = activeBucketStart(endTs);
        List<PerfMetricBucketRow> rows = perfMetricRepository.listDetailBuckets(
                normalizedModel, normalizedGroup, startTs, endTs);
        List<String> allowedGroups = loadActiveGroups();
        Map<PerfBucketKey, PerfCounterSnapshot> localSnapshots = perfMetricAggregator.snapshotAll();
        Optional<Map<PerfBucketKey, PerfCounterSnapshot>> redisSnapshots =
                redisActiveBucketStore.loadActiveBuckets(activeBucketTs, normalizedModel, normalizedGroup);
        return buildMetrics(normalizedModel, rows, normalizedGroup, startTs, endTs,
                activeBucketTs, allowedGroups, localSnapshots, redisSnapshots);
    }

    /**
     * 合并 DB、已完成本地桶与 Redis 活动桶。
     */
    private PerfMetricsView buildMetrics(String modelName,
                                         List<PerfMetricBucketRow> rows,
                                         String requestedGroup,
                                         long startTs,
                                         long endTs,
                                         long activeBucketTs,
                                         List<String> allowedGroups,
                                         Map<PerfBucketKey, PerfCounterSnapshot> localSnapshots,
                                         Optional<Map<PerfBucketKey, PerfCounterSnapshot>> redisSnapshots) {
        Map<String, Map<Long, PerfMetricCounter>> groupBuckets = new LinkedHashMap<>();
        for (PerfMetricBucketRow row : rows) {
            mergeDetailRow(groupBuckets, row);
        }
        // 已完成本地桶可能尚未刷入 DB，始终参与合并。
        mergeDetailSnapshots(groupBuckets, localSnapshots, modelName, requestedGroup,
                startTs, endTs, activeBucketTs, true, false);
        if (redisSnapshots.isPresent()) {
            // Redis 当前桶已包含本节点，必须替换同时间桶。
            removeDetailBucket(groupBuckets, activeBucketTs);
            mergeDetailSnapshots(groupBuckets, redisSnapshots.get(), modelName, requestedGroup,
                    startTs, endTs, activeBucketTs, false, true);
        } else {
            mergeDetailSnapshots(groupBuckets, localSnapshots, modelName, requestedGroup,
                    startTs, endTs, activeBucketTs, false, true);
        }
        List<PerfMetricGroupView> groups = buildGroupViews(groupBuckets, allowedGroups);
        return new PerfMetricsView(modelName, SERIES_SCHEMA, groups);
    }

    private void mergeDetailRow(Map<String, Map<Long, PerfMetricCounter>> groupBuckets, PerfMetricBucketRow row) {
        if (row.getGroup() == null || row.getGroup().isBlank()) {
            return;
        }
        // DB 查询已按 group + bucket 聚合
        PerfMetricCounter counter = counterFrom(row);
        if (counter.getRequestCount() <= 0L) {
            return;
        }
        groupBuckets.computeIfAbsent(row.getGroup(), ignored -> new LinkedHashMap<>())
                .computeIfAbsent(row.getBucketTs(), ignored -> new PerfMetricCounter())
                .add(counter);
    }

    private void mergeDetailSnapshots(Map<String, Map<Long, PerfMetricCounter>> groupBuckets,
                                      Map<PerfBucketKey, PerfCounterSnapshot> snapshots,
                                      String modelName,
                                      String requestedGroup,
                                      long startTs,
                                      long endTs,
                                      long activeBucketTs,
                                      boolean includeCompleted,
                                      boolean includeActive) {
        for (Map.Entry<PerfBucketKey, PerfCounterSnapshot> entry : snapshots.entrySet()) {
            PerfBucketKey key = entry.getKey();
            if (!modelName.equals(key.getModelName()) || key.getBucketTs() < startTs || key.getBucketTs() > endTs) {
                continue;
            }
            boolean activeBucket = key.getBucketTs() == activeBucketTs;
            if ((activeBucket && !includeActive) || (!activeBucket && !includeCompleted)) {
                continue;
            }
            // group 参数为空时保留所有分组，后续再过滤有效 group
            if (requestedGroup != null && !requestedGroup.equals(key.getGroup())) {
                continue;
            }
            PerfMetricCounter counter = PerfMetricCounter.fromSnapshot(entry.getValue());
            if (counter.getRequestCount() <= 0L) {
                continue;
            }
            groupBuckets.computeIfAbsent(key.getGroup(), ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(key.getBucketTs(), ignored -> new PerfMetricCounter())
                    .add(counter);
        }
    }

    /** 移除各分组中可能重复的活动桶。 */
    private void removeDetailBucket(Map<String, Map<Long, PerfMetricCounter>> groupBuckets, long bucketTs) {
        groupBuckets.values().forEach(buckets -> buckets.remove(bucketTs));
        groupBuckets.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private List<PerfMetricGroupView> buildGroupViews(Map<String, Map<Long, PerfMetricCounter>> groupBuckets,
                                                      List<String> allowedGroups) {
        Set<String> allowedGroupSet = new HashSet<>(allowedGroups);
        List<String> groups = new ArrayList<>(groupBuckets.keySet());
        Collections.sort(groups);
        List<PerfMetricGroupView> views = new ArrayList<>();
        for (String group : groups) {
            if (!allowedGroupSet.contains(group)) {
                continue;
            }
            Map<Long, PerfMetricCounter> buckets = groupBuckets.get(group);
            // Go series 按 bucket 时间升序返回
            List<Long> timestamps = new ArrayList<>(buckets.keySet());
            Collections.sort(timestamps);
            PerfMetricCounter total = new PerfMetricCounter();
            List<PerfMetricSeriesPointView> series = new ArrayList<>();
            for (Long timestamp : timestamps) {
                PerfMetricCounter counter = buckets.get(timestamp);
                total.add(counter);
                series.add(new PerfMetricSeriesPointView(
                        timestamp,
                        counter.averageTtftMs(),
                        counter.averageLatencyMs(),
                        counter.successRateRaw(),
                        counter.averageTpsRaw()));
            }
            views.add(new PerfMetricGroupView(
                    group,
                    total.averageTtftMs(),
                    total.averageLatencyMs(),
                    total.successRateRaw(),
                    total.averageTpsRaw(),
                    series));
        }
        return views;
    }

    /**
     * 汇总 DB、已完成本地桶与 Redis 活动桶。
     */
    private PerfSummaryAllView buildSummary(List<PerfMetricSummaryBucketRow> rows,
                                            long startTs,
                                            long endTs,
                                            long activeBucketTs,
                                            List<String> allowedGroups,
                                            Map<PerfBucketKey, PerfCounterSnapshot> localSnapshots,
                                            Optional<Map<PerfBucketKey, PerfCounterSnapshot>> redisSnapshots) {
        Map<String, Map<Long, PerfMetricCounter>> modelBuckets = new LinkedHashMap<>();
        for (PerfMetricSummaryBucketRow row : rows) {
            if (row.getModelName() == null || row.getModelName().isBlank()) {
                continue;
            }
            PerfMetricCounter counter = counterFrom(row);
            if (counter.getRequestCount() <= 0L) {
                continue;
            }
            modelBuckets.computeIfAbsent(row.getModelName(), ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(row.getBucketTs(), ignored -> new PerfMetricCounter())
                    .add(counter);
        }
        mergeSummarySnapshots(modelBuckets, localSnapshots, startTs, endTs,
                activeBucketTs, allowedGroups, true, false);
        if (redisSnapshots.isPresent()) {
            // 汇总查询同样以 Redis 当前桶为唯一权威来源。
            removeSummaryBucket(modelBuckets, activeBucketTs);
            mergeSummarySnapshots(modelBuckets, redisSnapshots.get(), startTs, endTs,
                    activeBucketTs, allowedGroups, false, true);
        } else {
            mergeSummarySnapshots(modelBuckets, localSnapshots, startTs, endTs,
                    activeBucketTs, allowedGroups, false, true);
        }

        Map<String, PerfMetricCounter> totals = buildSummaryTotals(modelBuckets);

        List<PerfModelSummaryView> models = new ArrayList<>();
        for (Map.Entry<String, PerfMetricCounter> entry : totals.entrySet()) {
            PerfMetricCounter total = entry.getValue();
            models.add(new PerfModelSummaryView(
                    entry.getKey(),
                    total.averageLatencyMs(),
                    total.successRate(),
                    total.averageTps(),
                    buildRecentSuccessRates(modelBuckets.get(entry.getKey())),
                    total.getRequestCount()
            ));
        }
        models.sort(Comparator.comparingLong(PerfModelSummaryView::getRequestCount).reversed());
        return new PerfSummaryAllView(models);
    }

    private List<Double> buildRecentSuccessRates(Map<Long, PerfMetricCounter> buckets) {
        if (buckets == null || buckets.isEmpty()) {
            return List.of();
        }
        List<Long> timestamps = new ArrayList<>(buckets.keySet());
        Collections.sort(timestamps);
        int fromIndex = Math.max(timestamps.size() - 3, 0);
        List<Double> rates = new ArrayList<>();
        for (int index = fromIndex; index < timestamps.size(); index++) {
            rates.add(buckets.get(timestamps.get(index)).successRate());
        }
        return rates;
    }

    /**
     * 合并指定来源的性能桶到当前查询结果。
     * 只合并 bucketTs ∈ [startTs, endTs] 且 group 属于允许集合的桶
     */
    private void mergeSummarySnapshots(Map<String, Map<Long, PerfMetricCounter>> modelBuckets,
                                       Map<PerfBucketKey, PerfCounterSnapshot> snapshots,
                                       long startTs,
                                       long endTs,
                                       long activeBucketTs,
                                       List<String> allowedGroups,
                                       boolean includeCompleted,
                                       boolean includeActive) {
        if (snapshots.isEmpty()) {
            return;
        }
        Set<String> allowedGroupSet = allowedGroups == null ? null : new HashSet<>(allowedGroups);
        for (Map.Entry<PerfBucketKey, PerfCounterSnapshot> entry : snapshots.entrySet()) {
            PerfBucketKey key = entry.getKey();
            if (key.getBucketTs() < startTs || key.getBucketTs() > endTs) {
                continue;
            }
            boolean activeBucket = key.getBucketTs() == activeBucketTs;
            if ((activeBucket && !includeActive) || (!activeBucket && !includeCompleted)) {
                continue;
            }
            if (allowedGroupSet != null && !allowedGroupSet.contains(key.getGroup())) {
                continue;
            }
            PerfMetricCounter counter = PerfMetricCounter.fromSnapshot(entry.getValue());
            if (counter.getRequestCount() <= 0L) {
                continue;
            }
            modelBuckets.computeIfAbsent(key.getModelName(), ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(key.getBucketTs(), ignored -> new PerfMetricCounter())
                    .add(counter);
        }
    }

    /** 移除各模型中可能重复的活动桶。 */
    private void removeSummaryBucket(Map<String, Map<Long, PerfMetricCounter>> modelBuckets, long bucketTs) {
        modelBuckets.values().forEach(buckets -> buckets.remove(bucketTs));
        modelBuckets.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private Map<String, PerfMetricCounter> buildSummaryTotals(
            Map<String, Map<Long, PerfMetricCounter>> modelBuckets) {
        Map<String, PerfMetricCounter> totals = new LinkedHashMap<>();
        for (Map.Entry<String, Map<Long, PerfMetricCounter>> modelEntry : modelBuckets.entrySet()) {
            PerfMetricCounter total = new PerfMetricCounter();
            for (PerfMetricCounter counter : modelEntry.getValue().values()) {
                total.add(counter);
            }
            if (total.getRequestCount() > 0L) {
                totals.put(modelEntry.getKey(), total);
            }
        }
        return totals;
    }

    private PerfMetricCounter counterFrom(PerfMetricBucketRow row) {
        return PerfMetricCounter.from(
                safeLong(row.getRequestCount()),
                safeLong(row.getSuccessCount()),
                safeLong(row.getTotalLatencyMs()),
                safeLong(row.getTtftSumMs()),
                safeLong(row.getTtftCount()),
                safeLong(row.getOutputTokens()),
                safeLong(row.getGenerationMs()));
    }

    private PerfMetricCounter counterFrom(PerfMetricSummaryBucketRow row) {
        return PerfMetricCounter.from(
                safeLong(row.getRequestCount()),
                safeLong(row.getSuccessCount()),
                safeLong(row.getTotalLatencyMs()),
                0L,
                0L,
                safeLong(row.getOutputTokens()),
                safeLong(row.getGenerationMs()));
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }

    private long nowSeconds() {
        return clock.instant().getEpochSecond();
    }

    /** 按当前配置对齐活动桶起点。 */
    private long activeBucketStart(long timestampSeconds) {
        long bucketSeconds = PerfBucketTimeStrategy.resolveBucketSeconds(
                newApiProperties.getPerfMetrics().getBucketTime());
        return PerfBucketTimeStrategy.alignBucketStart(timestampSeconds, bucketSeconds);
    }

    private List<String> loadActiveGroups() {
        Map<String, BigDecimal> groupRatios = optionService.getValue("GroupRatio")
                .map(this::parseGroupRatios)
                .orElseGet(this::buildDefaultGroupRatios);
        List<String> groups = new ArrayList<>(groupRatios.keySet());
        groups.add("auto");
        return groups;
    }

    private Map<String, BigDecimal> parseGroupRatios(String value) {
        if (value == null || value.isBlank()) {
            return buildDefaultGroupRatios();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<LinkedHashMap<String, BigDecimal>>() {
            });
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid GroupRatio option");
        }
    }

    private Map<String, BigDecimal> buildDefaultGroupRatios() {
        Map<String, BigDecimal> ratios = new LinkedHashMap<>();
        ratios.put("default", BigDecimal.ONE);
        ratios.put("vip", BigDecimal.ONE);
        ratios.put("svip", BigDecimal.ONE);
        return ratios;
    }

    private int normalizeHours(Integer hours) {
        if (hours == null || hours <= 0) {
            return DEFAULT_HOURS;
        }
        return Math.min(hours, MAX_HOURS);
    }

    private String normalizeModel(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            // Go detail 接口缺 model 时返回 400
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "model is required");
        }
        return modelName.trim();
    }

    private String normalizeGroup(String group) {
        if (group == null || group.isBlank()) {
            return null;
        }
        return group.trim();
    }

    private void ensurePersistenceAvailable() {
        if (!perfMetricRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Perf metric persistence is not available");
        }
    }

}
