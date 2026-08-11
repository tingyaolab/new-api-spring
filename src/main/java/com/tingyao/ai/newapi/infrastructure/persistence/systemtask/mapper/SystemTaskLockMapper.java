package com.tingyao.ai.newapi.infrastructure.persistence.systemtask.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskLockEntity;
import org.apache.ibatis.annotations.Param;
public interface SystemTaskLockMapper extends BaseMapper<SystemTaskLockEntity> {

    int updateExpiredLock(@Param("type") String type,
                          @Param("taskId") String taskId,
                          @Param("runnerId") String runnerId,
                          @Param("now") long now,
                          @Param("lockUntil") long lockUntil);

    int renewLock(@Param("taskId") String taskId,
                  @Param("runnerId") String runnerId,
                  @Param("now") long now,
                  @Param("lockUntil") long lockUntil);

    int deleteHeldLock(@Param("taskId") String taskId,
                       @Param("runnerId") String runnerId);
}
