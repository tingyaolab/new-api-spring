package com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import org.apache.ibatis.annotations.Param;

public interface SubscriptionOrderMapper extends BaseMapper<SubscriptionOrderEntity> {

    SubscriptionOrderEntity selectByTradeNoForUpdate(@Param("tradeNo") String tradeNo);

    int expirePendingEpayOrder(@Param("tradeNo") String tradeNo,
                               @Param("completedAt") long completedAt);
}
