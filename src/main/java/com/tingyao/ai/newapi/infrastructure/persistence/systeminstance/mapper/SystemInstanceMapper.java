package com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.entity.SystemInstanceEntity;
import org.apache.ibatis.annotations.Param;

public interface SystemInstanceMapper extends BaseMapper<SystemInstanceEntity> {

    /**
     * 按节点名覆盖心跳
     */
    int upsertInstance(@Param("instance") SystemInstanceEntity instance);
}
