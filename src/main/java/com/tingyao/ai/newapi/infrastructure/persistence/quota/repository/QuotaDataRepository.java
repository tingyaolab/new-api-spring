package com.tingyao.ai.newapi.infrastructure.persistence.quota.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.mapper.QuotaDataMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.FlowQuotaDataRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaTotalRow;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class QuotaDataRepository {

    private final ObjectProvider<QuotaDataMapper> quotaDataMapperProvider;

    public QuotaDataRepository(ObjectProvider<QuotaDataMapper> quotaDataMapperProvider) {
        this.quotaDataMapperProvider = quotaDataMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return quotaDataMapperProvider.getIfAvailable() != null;
    }

    public void aggregate(QuotaDataEntity quotaDataEntity) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null || quotaDataEntity == null) {
            return;
        }

        int updatedRows = quotaDataMapper.increaseQuotaData(quotaDataEntity);
        if (updatedRows == 0) {
            quotaDataMapper.insert(quotaDataEntity);
        }
    }

    public List<QuotaDataEntity> listRecentByTokenId(Integer tokenId, int maxItems) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null || tokenId == null || tokenId <= 0 || maxItems <= 0) {
            return List.of();
        }

        LambdaQueryWrapper<QuotaDataEntity> queryWrapper = new LambdaQueryWrapper<QuotaDataEntity>()
                .eq(QuotaDataEntity::getTokenId, tokenId)
                .orderByDesc(QuotaDataEntity::getCreatedAt)
                .last("LIMIT " + maxItems);
        return quotaDataMapper.selectList(queryWrapper);
    }

    public List<QuotaDataEntity> listAllQuotaDates(long startTimestamp, long endTimestamp, String username) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectAllQuotaDates(startTimestamp, endTimestamp, username);
    }

    public List<QuotaDataEntity> listQuotaDataGroupByUser(long startTimestamp, long endTimestamp) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectQuotaDataGroupByUser(startTimestamp, endTimestamp);
    }

    public List<QuotaDataEntity> listByUserIdAndTimeRange(Integer userId, Long startTimestamp, Long endTimestamp) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null || userId == null || userId <= 0) {
            return List.of();
        }

        LambdaQueryWrapper<QuotaDataEntity> queryWrapper = new LambdaQueryWrapper<QuotaDataEntity>()
                .eq(QuotaDataEntity::getUserId, userId)
                .ge(startTimestamp != null && startTimestamp > 0, QuotaDataEntity::getCreatedAt, startTimestamp)
                .le(endTimestamp != null && endTimestamp > 0, QuotaDataEntity::getCreatedAt, endTimestamp)
                .orderByAsc(QuotaDataEntity::getCreatedAt);
        return quotaDataMapper.selectList(queryWrapper);
    }

    public List<QuotaDataEntity> listQuotaDataByUserId(Integer userId, long startTimestamp, long endTimestamp) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null || userId == null || userId <= 0) {
            return List.of();
        }
        return quotaDataMapper.selectQuotaDataByUserId(userId, startTimestamp, endTimestamp);
    }

    public List<FlowQuotaDataRow> listRootFlowQuotaData(long startTimestamp, long endTimestamp, String username) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectRootFlowQuotaData(startTimestamp, endTimestamp, username);
    }

    public List<FlowQuotaDataRow> listAdminFlowQuotaData(long startTimestamp, long endTimestamp, String username) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectAdminFlowQuotaData(startTimestamp, endTimestamp, username);
    }

    public List<FlowQuotaDataRow> listSelfFlowQuotaData(long startTimestamp, long endTimestamp, Integer userId) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null || userId == null || userId <= 0) {
            return List.of();
        }
        return quotaDataMapper.selectSelfFlowQuotaData(startTimestamp, endTimestamp, userId);
    }

    public List<RankingQuotaTotalRow> listRankingQuotaTotals(long startTimestamp, long endTimestamp) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectRankingQuotaTotals(startTimestamp, endTimestamp);
    }

    public List<RankingQuotaBucketRow> listRankingQuotaBuckets(long startTimestamp,
                                                                long endTimestamp,
                                                                long bucketSize) {
        QuotaDataMapper quotaDataMapper = quotaDataMapperProvider.getIfAvailable();
        if (quotaDataMapper == null) {
            return List.of();
        }
        return quotaDataMapper.selectRankingQuotaBuckets(startTimestamp, endTimestamp, bucketSize);
    }
}
