package com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPreConsumeRecordEntity;
import org.apache.ibatis.annotations.Param;

public interface SubscriptionPreConsumeRecordMapper extends BaseMapper<SubscriptionPreConsumeRecordEntity> {

    SubscriptionPreConsumeRecordEntity selectByRequestIdForUpdate(@Param("requestId") String requestId);

    int markRefunded(@Param("id") Integer id, @Param("updatedAt") long updatedAt);

    int deleteUpdatedBefore(@Param("cutoff") long cutoff);
}
