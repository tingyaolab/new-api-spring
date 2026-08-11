package com.tingyao.ai.newapi.infrastructure.persistence.perf.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.entity.PerfMetricEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.perf.model.PerfMetricSummaryBucketRow;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PerfMetricMapper extends BaseMapper<PerfMetricEntity> {

    List<PerfMetricSummaryBucketRow> selectSummaryBuckets(@Param("startTs") long startTs,
                                                          @Param("endTs") long endTs,
                                                          @Param("groups") List<String> groups);

    List<PerfMetricBucketRow> selectDetailBuckets(@Param("modelName") String modelName,
                                                  @Param("group") String group,
                                                  @Param("startTs") long startTs,
                                                  @Param("endTs") long endTs);

    /**
     * 按 (model + group + bucket_ts) 增量累加 upsert
     * 对应 Go model.UpsertPerfMetric
     */
    int upsertIncrement(@Param("entity") PerfMetricEntity entity);

    /**
     * 删除早于 cutoffTs 的历史桶
     * 对应 Go model.DeletePerfMetricsBefore
     */
    int deletePerfMetricsBefore(@Param("cutoffTs") long cutoffTs);
}
