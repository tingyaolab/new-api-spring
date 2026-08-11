package com.tingyao.ai.newapi.infrastructure.persistence.log.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.domain.log.LogSearchCriteria;
import com.tingyao.ai.newapi.domain.log.LogStatResult;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface LogMapper extends BaseMapper<LogEntity> {

    List<LogEntity> selectLogs(@Param("criteria") LogSearchCriteria criteria,
                               @Param("offset") int offset,
                               @Param("limit") int limit,
                               @Param("withChannelName") boolean withChannelName,
                               @Param("userView") boolean userView);

    long countLogs(@Param("criteria") LogSearchCriteria criteria,
                   @Param("userView") boolean userView);

    Integer sumQuota(@Param("criteria") LogSearchCriteria criteria);

    LogStatResult sumRpmTpm(@Param("criteria") LogSearchCriteria criteria,
                            @Param("recentSince") long recentSince);

    long countBefore(@Param("targetTimestamp") long targetTimestamp);

    int deleteBatchBefore(@Param("targetTimestamp") long targetTimestamp,
                          @Param("batchSize") int batchSize);
}
