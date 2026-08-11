package com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import org.apache.ibatis.annotations.Param;

public interface SubscriptionPlanMapper extends BaseMapper<SubscriptionPlanEntity> {

    int updatePlan(@Param("plan") SubscriptionPlanEntity plan,
                   @Param("updateAllowBalancePay") boolean updateAllowBalancePay,
                   @Param("updateAllowWalletOverflow") boolean updateAllowWalletOverflow);

    int updateStatus(@Param("id") Integer id,
                     @Param("enabled") boolean enabled,
                     @Param("updatedAt") long updatedAt);
}
