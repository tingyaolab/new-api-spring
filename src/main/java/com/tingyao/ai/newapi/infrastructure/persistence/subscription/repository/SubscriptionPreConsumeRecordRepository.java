package com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPreConsumeRecordEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.mapper.SubscriptionPreConsumeRecordMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class SubscriptionPreConsumeRecordRepository {

    private final ObjectProvider<SubscriptionPreConsumeRecordMapper> recordMapperProvider;

    public SubscriptionPreConsumeRecordRepository(ObjectProvider<SubscriptionPreConsumeRecordMapper> recordMapperProvider) {
        this.recordMapperProvider = recordMapperProvider;
    }

    public Optional<SubscriptionPreConsumeRecordEntity> findByRequestIdForUpdate(String requestId) {
        SubscriptionPreConsumeRecordMapper mapper = recordMapperProvider.getIfAvailable();
        if (mapper == null || requestId == null || requestId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectByRequestIdForUpdate(requestId.trim()));
    }

    public boolean isPersistenceAvailable() {
        return recordMapperProvider.getIfAvailable() != null;
    }

    public Optional<SubscriptionPreConsumeRecordEntity> findByRequestId(String requestId) {
        SubscriptionPreConsumeRecordMapper mapper = recordMapperProvider.getIfAvailable();
        if (mapper == null || requestId == null || requestId.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<SubscriptionPreConsumeRecordEntity> queryWrapper = new LambdaQueryWrapper<SubscriptionPreConsumeRecordEntity>()
                .eq(SubscriptionPreConsumeRecordEntity::getRequestId, requestId.trim())
                .last("LIMIT 1");
        return Optional.ofNullable(mapper.selectOne(queryWrapper));
    }

    public void insert(SubscriptionPreConsumeRecordEntity recordEntity) {
        SubscriptionPreConsumeRecordMapper mapper = recordMapperProvider.getIfAvailable();
        if (mapper == null || recordEntity == null) {
            return;
        }
        mapper.insert(recordEntity);
    }

    public boolean markRefunded(Integer id, long updatedAt) {
        SubscriptionPreConsumeRecordMapper mapper = recordMapperProvider.getIfAvailable();
        if (mapper == null || id == null) {
            return false;
        }
        return mapper.markRefunded(id, updatedAt) > 0;
    }

    public long deleteUpdatedBefore(long cutoff) {
        SubscriptionPreConsumeRecordMapper mapper = recordMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0L;
        }
        return mapper.deleteUpdatedBefore(cutoff);
    }
}
