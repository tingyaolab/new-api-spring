package com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.mapper.RedemptionMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public class RedemptionRepository {

    private final ObjectProvider<RedemptionMapper> redemptionMapperProvider;

    public RedemptionRepository(ObjectProvider<RedemptionMapper> redemptionMapperProvider) {
        this.redemptionMapperProvider = redemptionMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return redemptionMapperProvider.getIfAvailable() != null;
    }

    public boolean insert(RedemptionEntity redemptionEntity) {
        return requireMapper().insert(redemptionEntity) > 0;
    }

    public IPage<RedemptionEntity> listAll(Page<RedemptionEntity> page) {
        return requireMapper().selectAllPage(page);
    }

    public IPage<RedemptionEntity> search(Page<RedemptionEntity> page,
                                           String keyword,
                                           Integer keywordId,
                                           String status,
                                           long now) {
        return requireMapper().searchPage(page, keyword, keywordId, status, now);
    }

    public Optional<RedemptionEntity> findById(Integer id) {
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        LambdaQueryWrapper<RedemptionEntity> queryWrapper = new LambdaQueryWrapper<RedemptionEntity>()
                .eq(RedemptionEntity::getId, id)
                .isNull(RedemptionEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(requireMapper().selectOne(queryWrapper));
    }

    public Optional<RedemptionEntity> findActiveByKeyForUpdate(String key) {
        if (key == null || key.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(requireMapper().selectActiveByKeyForUpdate(key));
    }

    public boolean markEnabledUsed(Integer id, Integer userId, long redeemedTime) {
        return requireMapper().markEnabledUsed(id, userId, redeemedTime) > 0;
    }

    public boolean updateAdministrative(RedemptionEntity redemptionEntity) {
        return requireMapper().updateAdministrative(redemptionEntity) > 0;
    }

    public boolean softDeleteById(Integer id, LocalDateTime deletedAt) {
        return requireMapper().softDeleteById(id, deletedAt) > 0;
    }

    public int softDeleteInvalid(long now, LocalDateTime deletedAt) {
        return requireMapper().softDeleteInvalid(now, deletedAt);
    }

    private RedemptionMapper requireMapper() {
        RedemptionMapper redemptionMapper = redemptionMapperProvider.getIfAvailable();
        if (redemptionMapper == null) {
            throw new IllegalStateException("Redemption persistence is not available");
        }
        return redemptionMapper;
    }
}
