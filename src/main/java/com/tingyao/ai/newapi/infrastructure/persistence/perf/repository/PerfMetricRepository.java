package com.tingyao.ai.newapi.infrastructure.persistence.perf.repository;

import com.tingyao.ai.newapi.infrastructure.persistence.perf.entity.PerfMetricEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.mapper.PerfMetricMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricSummaryBucketRow;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class PerfMetricRepository {

    private final ObjectProvider<PerfMetricMapper> perfMetricMapperProvider;

    public PerfMetricRepository(ObjectProvider<PerfMetricMapper> perfMetricMapperProvider) {
        this.perfMetricMapperProvider = perfMetricMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return perfMetricMapperProvider.getIfAvailable() != null;
    }

    public List<PerfMetricSummaryBucketRow> listSummaryBuckets(long startTs, long endTs, List<String> groups) {
        PerfMetricMapper perfMetricMapper = perfMetricMapperProvider.getIfAvailable();
        if (perfMetricMapper == null || groups == null || groups.isEmpty()) {
            return List.of();
        }
        return perfMetricMapper.selectSummaryBuckets(startTs, endTs, groups);
    }

    public List<PerfMetricBucketRow> listDetailBuckets(String modelName, String group, long startTs, long endTs) {
        PerfMetricMapper perfMetricMapper = perfMetricMapperProvider.getIfAvailable();
        if (perfMetricMapper == null || modelName == null || modelName.isBlank()) {
            return List.of();
        }
        return perfMetricMapper.selectDetailBuckets(modelName, group, startTs, endTs);
    }

    /**
     * 增量 upsert 单个桶
     * 未启用持久化时返回 -1，调用方需据此回滚内存桶
     */
    public int upsertIncrement(PerfMetricEntity entity) {
        PerfMetricMapper perfMetricMapper = perfMetricMapperProvider.getIfAvailable();
        if (perfMetricMapper == null || entity == null) {
            return -1;
        }
        return perfMetricMapper.upsertIncrement(entity);
    }

    /**
     * 删除早于 cutoffTs 的桶
     */
    public int deletePerfMetricsBefore(long cutoffTs) {
        PerfMetricMapper perfMetricMapper = perfMetricMapperProvider.getIfAvailable();
        if (perfMetricMapper == null || cutoffTs <= 0L) {
            return 0;
        }
        return perfMetricMapper.deletePerfMetricsBefore(cutoffTs);
    }
}
