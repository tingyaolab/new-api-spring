package com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface UserSubscriptionMapper extends BaseMapper<UserSubscriptionEntity> {

    Long selectCurrentTimestamp();

    UserSubscriptionEntity selectByIdForUpdate(@Param("id") Integer id);

    List<UserSubscriptionEntity> selectDueForExpiration(@Param("now") long now, @Param("limit") int limit);

    int expireDueByUser(@Param("userId") Integer userId,
                        @Param("now") long now,
                        @Param("updatedAt") long updatedAt);

    int countActiveUpgradedByUser(@Param("userId") Integer userId, @Param("now") long now);

    UserSubscriptionEntity selectLatestExpiredGroupTransitionByUser(@Param("userId") Integer userId);

    List<UserSubscriptionEntity> selectDueForReset(@Param("now") long now, @Param("limit") int limit);

    UserSubscriptionEntity selectDueForResetByIdForUpdate(@Param("id") Integer id, @Param("now") long now);

    List<UserSubscriptionEntity> selectActiveForUpdate(@Param("userId") Integer userId, @Param("now") long now);

    List<UserSubscriptionEntity> selectActiveByUserAndPlanForUpdate(@Param("userId") Integer userId,
                                                                     @Param("planId") Integer planId,
                                                                     @Param("now") long now);

    List<UserSubscriptionEntity> selectActiveByPlanForUpdate(@Param("planId") Integer planId, @Param("now") long now);

    int reserveAmount(@Param("id") Integer id, @Param("amount") long amount, @Param("updatedAt") long updatedAt);

    int adjustAmount(@Param("id") Integer id, @Param("delta") long delta, @Param("updatedAt") long updatedAt);
}
