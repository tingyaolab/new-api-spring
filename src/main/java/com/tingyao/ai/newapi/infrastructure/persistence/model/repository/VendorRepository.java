package com.tingyao.ai.newapi.infrastructure.persistence.model.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.VendorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.mapper.VendorMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class VendorRepository {

    private static final int STATUS_ENABLED = 1;

    private final ObjectProvider<VendorMapper> vendorMapperProvider;

    public VendorRepository(ObjectProvider<VendorMapper> vendorMapperProvider) {
        this.vendorMapperProvider = vendorMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return vendorMapperProvider.getIfAvailable() != null;
    }

    public List<VendorEntity> listEnabledByIds(Collection<Integer> vendorIds) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || vendorIds == null || vendorIds.isEmpty()) {
            return List.of();
        }

        LambdaQueryWrapper<VendorEntity> queryWrapper = new LambdaQueryWrapper<VendorEntity>()
                .in(VendorEntity::getId, vendorIds)
                .eq(VendorEntity::getStatus, STATUS_ENABLED)
                .isNull(VendorEntity::getDeletedAt);
        return vendorMapper.selectList(queryWrapper);
    }

    public List<VendorEntity> listMetadata() {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null) {
            return List.of();
        }
        return vendorMapper.selectList(new LambdaQueryWrapper<VendorEntity>()
                .isNull(VendorEntity::getDeletedAt)
                .orderByAsc(VendorEntity::getId));
    }

    public Optional<VendorEntity> findById(Integer id) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || id == null) {
            return Optional.empty();
        }

        LambdaQueryWrapper<VendorEntity> queryWrapper = new LambdaQueryWrapper<VendorEntity>()
                .eq(VendorEntity::getId, id)
                .isNull(VendorEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(vendorMapper.selectOne(queryWrapper));
    }

    public Optional<VendorEntity> findByName(String name) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(vendorMapper.selectOne(new LambdaQueryWrapper<VendorEntity>()
                .eq(VendorEntity::getName, name.trim())
                .isNull(VendorEntity::getDeletedAt)
                .last("LIMIT 1")));
    }

    public long countVendors(String keyword) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null) {
            return 0;
        }
        return vendorMapper.selectCount(buildSearchWrapper(keyword));
    }

    public List<VendorEntity> searchVendors(String keyword, int offset, int pageSize) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null) {
            return List.of();
        }

        return vendorMapper.selectList(
                buildSearchWrapper(keyword)
                        .orderByDesc(VendorEntity::getId)
                        .last("LIMIT " + offset + ", " + pageSize)
        );
    }

    public List<Integer> listIdsByNameKeyword(String keyword) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || keyword == null || keyword.isBlank()) {
            return List.of();
        }

        return vendorMapper.selectList(new LambdaQueryWrapper<VendorEntity>()
                        .like(VendorEntity::getName, keyword.trim())
                        .isNull(VendorEntity::getDeletedAt)
                        .orderByAsc(VendorEntity::getId))
                .stream()
                .map(VendorEntity::getId)
                .toList();
    }

    public boolean existsByName(String name, Integer excludeVendorId) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || name == null || name.isBlank()) {
            return false;
        }

        LambdaQueryWrapper<VendorEntity> queryWrapper = new LambdaQueryWrapper<VendorEntity>()
                .eq(VendorEntity::getName, name.trim())
                .isNull(VendorEntity::getDeletedAt);
        if (excludeVendorId != null) {
            queryWrapper.ne(VendorEntity::getId, excludeVendorId);
        }
        return vendorMapper.selectCount(queryWrapper) > 0;
    }

    public void insert(VendorEntity vendorEntity) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || vendorEntity == null) {
            return;
        }
        vendorMapper.insert(vendorEntity);
    }

    public void update(VendorEntity vendorEntity) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || vendorEntity == null || vendorEntity.getId() == null) {
            return;
        }

        LambdaUpdateWrapper<VendorEntity> updateWrapper = new LambdaUpdateWrapper<VendorEntity>()
                .eq(VendorEntity::getId, vendorEntity.getId())
                .set(VendorEntity::getName, vendorEntity.getName())
                .set(VendorEntity::getDescription, vendorEntity.getDescription())
                .set(VendorEntity::getIcon, vendorEntity.getIcon())
                .set(VendorEntity::getStatus, vendorEntity.getStatus())
                .set(VendorEntity::getUpdatedTime, vendorEntity.getUpdatedTime());
        vendorMapper.update(null, updateWrapper);
    }

    public void softDelete(Integer id, LocalDateTime deletedAt) {
        VendorMapper vendorMapper = vendorMapperProvider.getIfAvailable();
        if (vendorMapper == null || id == null || deletedAt == null) {
            return;
        }

        VendorEntity vendorEntity = new VendorEntity();
        vendorEntity.setId(id);
        vendorEntity.setDeletedAt(deletedAt);
        vendorMapper.updateById(vendorEntity);
    }

    private LambdaQueryWrapper<VendorEntity> buildSearchWrapper(String keyword) {
        LambdaQueryWrapper<VendorEntity> queryWrapper = new LambdaQueryWrapper<VendorEntity>()
                .isNull(VendorEntity::getDeletedAt);
        if (keyword != null && !keyword.isBlank()) {
            String trimmedKeyword = keyword.trim();
            queryWrapper.and(wrapper -> wrapper.like(VendorEntity::getName, trimmedKeyword)
                    .or()
                    .like(VendorEntity::getDescription, trimmedKeyword));
        }
        return queryWrapper;
    }
}
