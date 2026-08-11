package com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper.UserSubscriptionMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class UserSubscriptionRepository {

    private static final String ACTIVE_STATUS = "active";

    private final ObjectProvider<UserSubscriptionMapper> userSubscriptionMapperProvider;

    public UserSubscriptionRepository(ObjectProvider<UserSubscriptionMapper> userSubscriptionMapperProvider) {
        this.userSubscriptionMapperProvider = userSubscriptionMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return userSubscriptionMapperProvider.getIfAvailable() != null;
    }

    public Optional<UserSubscriptionEntity> findById(Integer id) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectById(id));
    }

    public Optional<UserSubscriptionEntity> findByIdForUpdate(Integer id) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectByIdForUpdate(id));
    }

    public List<UserSubscriptionEntity> findDueForExpiration(long now, int limit) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || limit <= 0) {
            return List.of();
        }
        return mapper.selectDueForExpiration(now, limit);
    }

    public int expireDueByUser(Integer userId, long now, long updatedAt) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return 0;
        }
        return mapper.expireDueByUser(userId, now, updatedAt);
    }

    public boolean hasActiveUpgradedSubscription(Integer userId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return false;
        }
        Integer count = mapper.countActiveUpgradedByUser(userId, now);
        return count != null && count > 0;
    }

    public Optional<UserSubscriptionEntity> findLatestExpiredGroupTransitionByUser(Integer userId) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectLatestExpiredGroupTransitionByUser(userId));
    }

    public List<UserSubscriptionEntity> findDueForReset(long now, int limit) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || limit <= 0) {
            return List.of();
        }
        return mapper.selectDueForReset(now, limit);
    }

    public Optional<UserSubscriptionEntity> findDueForResetByIdForUpdate(Integer id, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectDueForResetByIdForUpdate(id, now));
    }

    public long countByUserAndPlan(Integer userId, Integer planId) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null || planId == null) {
            return 0L;
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .eq(UserSubscriptionEntity::getPlanId, planId);
        return mapper.selectCount(queryWrapper);
    }

    public void insert(UserSubscriptionEntity subscription) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(subscription);
        }
    }

    public long getDatabaseTimestamp() {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0L;
        }
        Long timestamp = mapper.selectCurrentTimestamp();
        return timestamp == null ? 0L : timestamp;
    }

    public boolean hasActiveSubscription(Integer userId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return false;
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .eq(UserSubscriptionEntity::getStatus, ACTIVE_STATUS)
                .gt(UserSubscriptionEntity::getEndTime, now);
        return mapper.selectCount(queryWrapper) > 0;
    }

    public boolean activeSubscriptionsAllowWalletOverflow(Integer userId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return true;
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .eq(UserSubscriptionEntity::getStatus, ACTIVE_STATUS)
                .eq(UserSubscriptionEntity::getAllowWalletOverflow, false)
                .gt(UserSubscriptionEntity::getEndTime, now);
        return mapper.selectCount(queryWrapper) == 0;
    }

    public List<UserSubscriptionEntity> findAllByUserId(Integer userId) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return List.of();
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .orderByDesc(UserSubscriptionEntity::getEndTime)
                .orderByDesc(UserSubscriptionEntity::getId);
        return mapper.selectList(queryWrapper);
    }

    public List<UserSubscriptionEntity> findAllActiveByUserId(Integer userId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return List.of();
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .eq(UserSubscriptionEntity::getStatus, ACTIVE_STATUS)
                .gt(UserSubscriptionEntity::getEndTime, now)
                .orderByDesc(UserSubscriptionEntity::getEndTime)
                .orderByDesc(UserSubscriptionEntity::getId);
        return mapper.selectList(queryWrapper);
    }

    public List<UserSubscriptionEntity> findActiveForUpdate(Integer userId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return List.of();
        }
        return mapper.selectActiveForUpdate(userId, now);
    }

    public List<UserSubscriptionEntity> findActiveByUserAndPlanForUpdate(Integer userId, Integer planId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null || planId == null) {
            return List.of();
        }
        return mapper.selectActiveByUserAndPlanForUpdate(userId, planId, now);
    }

    public List<UserSubscriptionEntity> findActiveByPlanForUpdate(Integer planId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || planId == null) {
            return List.of();
        }
        return mapper.selectActiveByPlanForUpdate(planId, now);
    }

    public boolean hasOtherActiveUpgradedSubscription(Integer userId, Integer excludedSubscriptionId, long now) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || userId == null || excludedSubscriptionId == null) {
            return false;
        }
        LambdaQueryWrapper<UserSubscriptionEntity> queryWrapper = new LambdaQueryWrapper<UserSubscriptionEntity>()
                .eq(UserSubscriptionEntity::getUserId, userId)
                .eq(UserSubscriptionEntity::getStatus, ACTIVE_STATUS)
                .gt(UserSubscriptionEntity::getEndTime, now)
                .ne(UserSubscriptionEntity::getId, excludedSubscriptionId)
                .ne(UserSubscriptionEntity::getUpgradeGroup, "");
        return mapper.selectCount(queryWrapper) > 0;
    }

    public void update(UserSubscriptionEntity subscription) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper != null && subscription != null && subscription.getId() != null) {
            mapper.updateById(subscription);
        }
    }

    public void deleteById(Integer id) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper != null && id != null) {
            mapper.deleteById(id);
        }
    }

    public boolean reserveAmount(Integer id, long amount, long updatedAt) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || id == null || amount <= 0) {
            return false;
        }
        return mapper.reserveAmount(id, amount, updatedAt) > 0;
    }

    public boolean adjustAmount(Integer id, long delta, long updatedAt) {
        UserSubscriptionMapper mapper = userSubscriptionMapperProvider.getIfAvailable();
        if (mapper == null || id == null || delta == 0) {
            return false;
        }
        return mapper.adjustAmount(id, delta, updatedAt) > 0;
    }
}
