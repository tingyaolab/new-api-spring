package com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionOrderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper.SubscriptionOrderMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class SubscriptionOrderRepository {

    private final ObjectProvider<SubscriptionOrderMapper> subscriptionOrderMapperProvider;

    public SubscriptionOrderRepository(ObjectProvider<SubscriptionOrderMapper> subscriptionOrderMapperProvider) {
        this.subscriptionOrderMapperProvider = subscriptionOrderMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return subscriptionOrderMapperProvider.getIfAvailable() != null;
    }

    public void insert(SubscriptionOrderEntity order) {
        requireMapper().insert(order);
    }

    public Optional<SubscriptionOrderEntity> findByTradeNo(String tradeNo) {
        if (tradeNo == null || tradeNo.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<SubscriptionOrderEntity> queryWrapper = new LambdaQueryWrapper<SubscriptionOrderEntity>()
                .eq(SubscriptionOrderEntity::getTradeNo, tradeNo.trim())
                .last("LIMIT 1");
        return Optional.ofNullable(requireMapper().selectOne(queryWrapper));
    }

    public Optional<SubscriptionOrderEntity> findByTradeNoForUpdate(String tradeNo) {
        if (tradeNo == null || tradeNo.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(requireMapper().selectByTradeNoForUpdate(tradeNo.trim()));
    }

    public void update(SubscriptionOrderEntity order) {
        requireMapper().updateById(order);
    }

    /** 仅允许把当前 Epay pending 订单变为 expired。 */
    public boolean expirePendingEpayOrder(String tradeNo, long completedAt) {
        return requireMapper().expirePendingEpayOrder(tradeNo, completedAt) > 0;
    }

    private SubscriptionOrderMapper requireMapper() {
        SubscriptionOrderMapper mapper = subscriptionOrderMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Subscription order persistence is not available");
        }
        return mapper;
    }
}
