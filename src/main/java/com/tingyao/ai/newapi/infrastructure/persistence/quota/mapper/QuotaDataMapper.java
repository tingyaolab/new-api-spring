package com.tingyao.ai.newapi.infrastructure.persistence.quota.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.FlowQuotaDataRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaTotalRow;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface QuotaDataMapper extends BaseMapper<QuotaDataEntity> {

    int increaseQuotaData(@Param("quotaData") QuotaDataEntity quotaData);

    List<QuotaDataEntity> selectAllQuotaDates(@Param("startTimestamp") long startTimestamp,
                                              @Param("endTimestamp") long endTimestamp,
                                              @Param("username") String username);

    List<QuotaDataEntity> selectQuotaDataGroupByUser(@Param("startTimestamp") long startTimestamp,
                                                     @Param("endTimestamp") long endTimestamp);

    List<QuotaDataEntity> selectQuotaDataByUserId(@Param("userId") Integer userId,
                                                  @Param("startTimestamp") long startTimestamp,
                                                  @Param("endTimestamp") long endTimestamp);

    List<FlowQuotaDataRow> selectRootFlowQuotaData(@Param("startTimestamp") long startTimestamp,
                                                   @Param("endTimestamp") long endTimestamp,
                                                   @Param("username") String username);

    List<FlowQuotaDataRow> selectAdminFlowQuotaData(@Param("startTimestamp") long startTimestamp,
                                                    @Param("endTimestamp") long endTimestamp,
                                                    @Param("username") String username);

    List<FlowQuotaDataRow> selectSelfFlowQuotaData(@Param("startTimestamp") long startTimestamp,
                                                   @Param("endTimestamp") long endTimestamp,
                                                   @Param("userId") Integer userId);

    List<RankingQuotaTotalRow> selectRankingQuotaTotals(@Param("startTimestamp") long startTimestamp,
                                                        @Param("endTimestamp") long endTimestamp);

    List<RankingQuotaBucketRow> selectRankingQuotaBuckets(@Param("startTimestamp") long startTimestamp,
                                                          @Param("endTimestamp") long endTimestamp,
                                                          @Param("bucketSize") long bucketSize);
}
