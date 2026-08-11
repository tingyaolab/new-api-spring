package com.tingyao.ai.newapi.infrastructure.persistence.checkin.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.entity.CheckinEntity;
import org.apache.ibatis.annotations.Param;

/** 签到数据访问 */
public interface CheckinMapper extends BaseMapper<CheckinEntity> {

    long sumQuotaByUserId(@Param("userId") Integer userId);
}
