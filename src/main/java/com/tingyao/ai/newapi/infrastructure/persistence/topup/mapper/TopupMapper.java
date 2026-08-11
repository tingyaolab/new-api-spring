package com.tingyao.ai.newapi.infrastructure.persistence.topup.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import org.apache.ibatis.annotations.Param;

public interface TopupMapper extends BaseMapper<TopupEntity> {

    int markPendingCompleted(@Param("tradeNo") String tradeNo,
                             @Param("completedAt") long completedAt,
                             @Param("completedBy") Integer completedBy);

    int markPendingEpayCompleted(@Param("tradeNo") String tradeNo,
                                 @Param("completedAt") long completedAt,
                                 @Param("paymentMethod") String paymentMethod);
}
