package com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper.SubscriptionPlanMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class SubscriptionPlanRepository {

    private final ObjectProvider<SubscriptionPlanMapper> subscriptionPlanMapperProvider;

    public SubscriptionPlanRepository(ObjectProvider<SubscriptionPlanMapper> subscriptionPlanMapperProvider) {
        this.subscriptionPlanMapperProvider = subscriptionPlanMapperProvider;
    }

    public Optional<SubscriptionPlanEntity> findById(Integer id) {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectById(id));
    }

    public boolean isPersistenceAvailable() {
        return subscriptionPlanMapperProvider.getIfAvailable() != null;
    }

    public List<SubscriptionPlanEntity> findEnabledPlans() {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        LambdaQueryWrapper<SubscriptionPlanEntity> queryWrapper = new LambdaQueryWrapper<SubscriptionPlanEntity>()
                .eq(SubscriptionPlanEntity::getEnabled, true)
                .orderByDesc(SubscriptionPlanEntity::getSortOrder)
                .orderByDesc(SubscriptionPlanEntity::getId);
        return mapper.selectList(queryWrapper);
    }

    public List<SubscriptionPlanEntity> findAllPlans() {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        LambdaQueryWrapper<SubscriptionPlanEntity> queryWrapper = new LambdaQueryWrapper<SubscriptionPlanEntity>()
                .orderByDesc(SubscriptionPlanEntity::getSortOrder)
                .orderByDesc(SubscriptionPlanEntity::getId);
        return mapper.selectList(queryWrapper);
    }

    public void insert(SubscriptionPlanEntity plan) {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(plan);
        }
    }

    public void updatePlan(SubscriptionPlanEntity plan,
                           boolean updateAllowBalancePay,
                           boolean updateAllowWalletOverflow) {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.updatePlan(plan, updateAllowBalancePay, updateAllowWalletOverflow);
        }
    }

    public void updateStatus(Integer id, boolean enabled, long updatedAt) {
        SubscriptionPlanMapper mapper = subscriptionPlanMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.updateStatus(id, enabled, updatedAt);
        }
    }
}
