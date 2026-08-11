package com.tingyao.ai.newapi.domain.perf;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricSummaryBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.repository.PerfMetricRepository;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricGroupView;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricsView;
import com.tingyao.ai.newapi.web.dto.perf.PerfModelSummaryView;
import com.tingyao.ai.newapi.web.dto.perf.PerfSummaryAllView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * PerfMetricQueryService 单元测试
 * 覆盖内存热桶与 DB 行的合并语义（对齐 Go QuerySummaryAll）
 */
class PerfMetricQueryServiceTest {

    private static final long NOW_SECONDS = 1_800_000_000L;

    private PerfMetricRepository perfMetricRepository;
    private PerfMetricAggregator perfMetricAggregator;
    private OptionService optionService;
    private PerfMetricRedisActiveBucketStore redisActiveBucketStore;
    private PerfMetricQueryService queryService;

    @BeforeEach
    void setUp() {
        perfMetricRepository = mock(PerfMetricRepository.class);
        perfMetricAggregator = mock(PerfMetricAggregator.class);
        optionService = mock(OptionService.class);
        redisActiveBucketStore = mock(PerfMetricRedisActiveBucketStore.class);
        NewApiProperties newApiProperties = new NewApiProperties();
        newApiProperties.getPerfMetrics().setBucketTime("hour");
        when(perfMetricRepository.isPersistenceAvailable()).thenReturn(true);
        when(optionService.getValue("GroupRatio")).thenReturn(Optional.empty());
        when(redisActiveBucketStore.loadActiveBuckets(anyLong())).thenReturn(Optional.empty());
        when(redisActiveBucketStore.loadActiveBuckets(anyLong(), anyString(), any()))
                .thenReturn(Optional.empty());
        queryService = new PerfMetricQueryService(
                perfMetricRepository,
                perfMetricAggregator,
                optionService,
                new ObjectMapper(),
                redisActiveBucketStore,
                newApiProperties,
                Clock.fixed(Instant.ofEpochSecond(NOW_SECONDS), ZoneOffset.UTC));
    }

    @Test
    void querySummary_mergesDbRowsAndHotBuckets() {
        // DB 行：gpt-4o 已落库 2 次成功
        PerfMetricSummaryBucketRow dbRow = new PerfMetricSummaryBucketRow();
        dbRow.setModelName("gpt-4o");
        dbRow.setBucketTs(nowSeconds() - 3600L);
        dbRow.setRequestCount(2L);
        dbRow.setSuccessCount(2L);
        dbRow.setTotalLatencyMs(400L);
        dbRow.setOutputTokens(20L);
        dbRow.setGenerationMs(400L);
        when(perfMetricRepository.listSummaryBuckets(anyLong(), anyLong(), any()))
                .thenReturn(List.of(dbRow));

        // 内存热桶：gpt-4o 当前桶 3 次成功；claude 未落库仅在内存
        Map<PerfBucketKey, PerfCounterSnapshot> hot = new HashMap<>();
        hot.put(new PerfBucketKey("gpt-4o", "default", nowSeconds() - 30L),
                new PerfCounterSnapshot(3L, 3L, 600L, 60L, 3L, 30L, 570L));
        hot.put(new PerfBucketKey("claude-3.5", "default", nowSeconds() - 30L),
                new PerfCounterSnapshot(1L, 1L, 100L, 20L, 1L, 5L, 80L));
        when(perfMetricAggregator.snapshotAll()).thenReturn(hot);

        PerfSummaryAllView view = queryService.querySummary(1);

        Map<String, PerfModelSummaryView> byModel = new HashMap<>();
        for (PerfModelSummaryView model : view.getModels()) {
            byModel.put(model.getModelName(), model);
        }
        // gpt-4o 合并后 5 次
        assertThat(byModel.get("gpt-4o").getRequestCount()).isEqualTo(5L);
        assertThat(byModel.get("gpt-4o").getAvgLatencyMs()).isEqualTo(200L);
        assertThat(byModel.get("gpt-4o").getSuccessRate()).isEqualTo(100.0D);
        // claude 仅来自热桶
        assertThat(byModel.get("claude-3.5").getRequestCount()).isEqualTo(1L);
    }

    @Test
    void querySummary_ignoresHotBucketsOutsideRange() {
        when(perfMetricRepository.listSummaryBuckets(anyLong(), anyLong(), any()))
                .thenReturn(List.of());
        // bucketTs 早于 startTs（超过 24 小时）→ 不合并
        Map<PerfBucketKey, PerfCounterSnapshot> hot = new HashMap<>();
        hot.put(new PerfBucketKey("gpt-4o", "default", nowSeconds() - 25L * 3600L),
                new PerfCounterSnapshot(9L, 9L, 900L, 0L, 0L, 0L, 0L));
        when(perfMetricAggregator.snapshotAll()).thenReturn(hot);

        PerfSummaryAllView view = queryService.querySummary(1);

        assertThat(view.getModels()).isEmpty();
    }

    @Test
    void querySummary_ignoresHotBucketsOutsideAllowedGroup() {
        when(perfMetricRepository.listSummaryBuckets(anyLong(), anyLong(), any()))
                .thenReturn(List.of());
        // group=unknown 不在 allowedGroups 里
        Map<PerfBucketKey, PerfCounterSnapshot> hot = new HashMap<>();
        hot.put(new PerfBucketKey("gpt-4o", "unknown-group", nowSeconds() - 30L),
                new PerfCounterSnapshot(4L, 4L, 400L, 0L, 0L, 0L, 0L));
        when(perfMetricAggregator.snapshotAll()).thenReturn(hot);

        PerfSummaryAllView view = queryService.querySummary(1);

        assertThat(view.getModels()).isEmpty();
    }

    @Test
    void querySummary_skipsEmptyHotSnapshots() {
        when(perfMetricRepository.listSummaryBuckets(anyLong(), anyLong(), any()))
                .thenReturn(List.of());
        Map<PerfBucketKey, PerfCounterSnapshot> hot = new HashMap<>();
        hot.put(new PerfBucketKey("gpt-4o", "default", nowSeconds() - 30L),
                new PerfCounterSnapshot(0L, 0L, 0L, 0L, 0L, 0L, 0L));
        when(perfMetricAggregator.snapshotAll()).thenReturn(hot);

        PerfSummaryAllView view = queryService.querySummary(1);

        assertThat(view.getModels()).isEmpty();
    }

    @Test
    void queryMetricsMergesDbRowsAndHotBucketsByGroup() {
        PerfMetricBucketRow dbRow = new PerfMetricBucketRow();
        dbRow.setModelName("gpt-4o");
        dbRow.setGroup("default");
        dbRow.setBucketTs(nowSeconds() - 300L);
        dbRow.setRequestCount(2L);
        dbRow.setSuccessCount(1L);
        dbRow.setTotalLatencyMs(400L);
        dbRow.setTtftSumMs(80L);
        dbRow.setTtftCount(2L);
        dbRow.setOutputTokens(20L);
        dbRow.setGenerationMs(400L);
        when(perfMetricRepository.listDetailBuckets(eq("gpt-4o"), eq(null), anyLong(), anyLong()))
                .thenReturn(List.of(dbRow));

        // 明细接口也要合并尚未 flush 的当前热桶
        Map<PerfBucketKey, PerfCounterSnapshot> hot = new HashMap<>();
        hot.put(new PerfBucketKey("gpt-4o", "default", nowSeconds() - 30L),
                new PerfCounterSnapshot(1L, 1L, 100L, 20L, 1L, 10L, 100L));
        hot.put(new PerfBucketKey("gpt-4o", "unknown-group", nowSeconds() - 30L),
                new PerfCounterSnapshot(1L, 1L, 100L, 20L, 1L, 10L, 100L));
        when(perfMetricAggregator.snapshotAll()).thenReturn(hot);

        PerfMetricsView view = queryService.queryMetrics("gpt-4o", null, 1);

        assertThat(view.getModelName()).isEqualTo("gpt-4o");
        assertThat(view.getSeriesSchema()).isEqualTo("dbcd0a3c01b55203");
        assertThat(view.getGroups()).extracting(PerfMetricGroupView::getGroup).containsExactly("default");
        assertThat(view.getGroups().get(0).getAvgTtftMs()).isEqualTo(33L);
        assertThat(view.getGroups().get(0).getSeries()).hasSize(2);
    }

    @Test
    void querySummaryUsesRedisAsSoleActiveBucketSource() {
        long activeBucketTs = activeBucketTs();
        PerfMetricSummaryBucketRow activeDbRow = new PerfMetricSummaryBucketRow();
        activeDbRow.setModelName("gpt-4o");
        activeDbRow.setBucketTs(activeBucketTs);
        activeDbRow.setRequestCount(2L);
        activeDbRow.setSuccessCount(2L);
        activeDbRow.setTotalLatencyMs(200L);
        when(perfMetricRepository.listSummaryBuckets(anyLong(), anyLong(), any()))
                .thenReturn(List.of(activeDbRow));
        when(perfMetricAggregator.snapshotAll()).thenReturn(Map.of(
                new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                new PerfCounterSnapshot(3L, 3L, 300L, 0L, 0L, 0L, 0L)));
        when(redisActiveBucketStore.loadActiveBuckets(activeBucketTs)).thenReturn(Optional.of(Map.of(
                new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                new PerfCounterSnapshot(5L, 4L, 1000L, 0L, 0L, 50L, 500L))));

        PerfSummaryAllView view = queryService.querySummary(1);

        PerfModelSummaryView model = view.getModels().get(0);
        assertThat(model.getRequestCount()).isEqualTo(5L);
        assertThat(model.getAvgLatencyMs()).isEqualTo(200L);
        assertThat(model.getSuccessRate()).isEqualTo(80.0D);
    }

    @Test
    void queryMetricsFallsBackToLocalActiveBucketWhenRedisUnavailable() {
        long activeBucketTs = activeBucketTs();
        when(perfMetricRepository.listDetailBuckets(eq("gpt-4o"), eq(null), anyLong(), anyLong()))
                .thenReturn(List.of());
        when(perfMetricAggregator.snapshotAll()).thenReturn(Map.of(
                new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                new PerfCounterSnapshot(2L, 1L, 400L, 40L, 2L, 20L, 200L)));
        when(redisActiveBucketStore.loadActiveBuckets(activeBucketTs, "gpt-4o", null))
                .thenReturn(Optional.empty());

        PerfMetricsView view = queryService.queryMetrics("gpt-4o", null, 1);

        assertThat(view.getGroups()).hasSize(1);
        assertThat(view.getGroups().get(0).getAvgLatencyMs()).isEqualTo(200L);
        assertThat(view.getGroups().get(0).getSuccessRate()).isEqualTo(50.0D);
    }

    @Test
    void queryMetricsReadsAllFrontendGroupsFromRedisIndex() {
        long activeBucketTs = activeBucketTs();
        when(perfMetricRepository.listDetailBuckets(eq("gpt-4o"), eq(null), anyLong(), anyLong()))
                .thenReturn(List.of());
        when(perfMetricAggregator.snapshotAll()).thenReturn(Map.of());
        when(redisActiveBucketStore.loadActiveBuckets(activeBucketTs, "gpt-4o", null))
                .thenReturn(Optional.of(Map.of(
                new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                new PerfCounterSnapshot(2L, 2L, 200L, 20L, 2L, 10L, 100L),
                new PerfBucketKey("gpt-4o", "vip", activeBucketTs),
                new PerfCounterSnapshot(1L, 1L, 300L, 30L, 1L, 10L, 100L))));

        PerfMetricsView view = queryService.queryMetrics("gpt-4o", null, 1);

        assertThat(view.getGroups()).extracting(PerfMetricGroupView::getGroup)
                .containsExactly("default", "vip");
        assertThat(view.getGroups().get(0).getAvgLatencyMs()).isEqualTo(100L);
        assertThat(view.getGroups().get(1).getAvgLatencyMs()).isEqualTo(300L);
    }

    @Test
    void queryMetricsDoesNotAddDbOrLocalCurrentBucketToRedis() {
        long activeBucketTs = activeBucketTs();
        PerfMetricBucketRow activeDbRow = new PerfMetricBucketRow();
        activeDbRow.setModelName("gpt-4o");
        activeDbRow.setGroup("default");
        activeDbRow.setBucketTs(activeBucketTs);
        activeDbRow.setRequestCount(2L);
        activeDbRow.setSuccessCount(2L);
        activeDbRow.setTotalLatencyMs(200L);
        when(perfMetricRepository.listDetailBuckets(eq("gpt-4o"), eq(null), anyLong(), anyLong()))
                .thenReturn(List.of(activeDbRow));
        when(perfMetricAggregator.snapshotAll()).thenReturn(Map.of(
                new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                new PerfCounterSnapshot(3L, 3L, 300L, 30L, 3L, 30L, 300L)));
        when(redisActiveBucketStore.loadActiveBuckets(activeBucketTs, "gpt-4o", null))
                .thenReturn(Optional.of(Map.of(
                        new PerfBucketKey("gpt-4o", "default", activeBucketTs),
                        new PerfCounterSnapshot(5L, 4L, 1000L, 50L, 5L, 50L, 500L))));

        PerfMetricsView view = queryService.queryMetrics("gpt-4o", null, 1);

        PerfMetricGroupView group = view.getGroups().get(0);
        assertThat(group.getAvgLatencyMs()).isEqualTo(200L);
        assertThat(group.getSuccessRate()).isEqualTo(80.0D);
        assertThat(group.getSeries()).hasSize(1);
    }

    private long nowSeconds() {
        return NOW_SECONDS;
    }

    private long activeBucketTs() {
        return PerfBucketTimeStrategy.alignBucketStart(NOW_SECONDS, 3600L);
    }
}
