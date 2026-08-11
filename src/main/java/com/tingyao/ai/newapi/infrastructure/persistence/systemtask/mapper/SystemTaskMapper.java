package com.tingyao.ai.newapi.infrastructure.persistence.systemtask.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import java.util.List;
import org.apache.ibatis.annotations.Param;
public interface SystemTaskMapper extends BaseMapper<SystemTaskEntity> {

    List<SystemTaskEntity> selectEarliestPendingByTypes(@Param("types") List<String> types);

    List<SystemTaskEntity> selectLatestByTypes(@Param("types") List<String> types);

    int markRunning(@Param("id") Long id,
                    @Param("type") String type,
                    @Param("runnerId") String runnerId,
                    @Param("now") long now);

    int updateStateIfLocked(@Param("taskId") String taskId,
                            @Param("runnerId") String runnerId,
                            @Param("state") String state,
                            @Param("now") long now);

    int finishIfLocked(@Param("taskId") String taskId,
                       @Param("runnerId") String runnerId,
                       @Param("status") String status,
                       @Param("result") String result,
                       @Param("error") String error,
                       @Param("now") long now);

    int markLeaseExpired(@Param("taskId") String taskId,
                         @Param("now") long now);
}
