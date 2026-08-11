package com.tingyao.ai.newapi.infrastructure.persistence.model.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.mapper.ModelMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class ModelRepository {

    private static final int STATUS_ENABLED = 1;

    private final ObjectProvider<ModelMapper> modelMapperProvider;

    public ModelRepository(ObjectProvider<ModelMapper> modelMapperProvider) {
        this.modelMapperProvider = modelMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return modelMapperProvider.getIfAvailable() != null;
    }

    public List<ModelEntity> listEnabledByNames(Collection<String> modelNames) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelNames == null || modelNames.isEmpty()) {
            return List.of();
        }

        LambdaQueryWrapper<ModelEntity> queryWrapper = new LambdaQueryWrapper<ModelEntity>()
                .in(ModelEntity::getModelName, modelNames)
                .eq(ModelEntity::getStatus, STATUS_ENABLED)
                .isNull(ModelEntity::getDeletedAt);
        return modelMapper.selectList(queryWrapper);
    }

    public List<ModelEntity> listEnabledMetadata() {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null) {
            return List.of();
        }
        return modelMapper.selectList(new LambdaQueryWrapper<ModelEntity>()
                .eq(ModelEntity::getStatus, STATUS_ENABLED)
                .isNull(ModelEntity::getDeletedAt)
                .orderByAsc(ModelEntity::getId));
    }

    public List<ModelEntity> listMetadata() {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null) {
            return List.of();
        }
        return modelMapper.selectList(new LambdaQueryWrapper<ModelEntity>()
                .isNull(ModelEntity::getDeletedAt)
                .orderByAsc(ModelEntity::getId));
    }

    public List<String> listModelNames(Collection<String> modelNames) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelNames == null || modelNames.isEmpty()) {
            return List.of();
        }
        List<ModelEntity> models = modelMapper.selectList(new LambdaQueryWrapper<ModelEntity>()
                        .select(ModelEntity::getModelName)
                        .in(ModelEntity::getModelName, modelNames)
                        .isNull(ModelEntity::getDeletedAt));
        List<String> names = new ArrayList<>();
        for (ModelEntity model : models) {
            names.add(model.getModelName());
        }
        return names;
    }

    public Optional<ModelEntity> findEnabledByName(String modelName) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelName == null || modelName.isBlank()) {
            return Optional.empty();
        }

        LambdaQueryWrapper<ModelEntity> queryWrapper = new LambdaQueryWrapper<ModelEntity>()
                .eq(ModelEntity::getModelName, modelName)
                .eq(ModelEntity::getStatus, STATUS_ENABLED)
                .isNull(ModelEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(modelMapper.selectOne(queryWrapper));
    }

    public Optional<ModelEntity> findByModelName(String modelName) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelName == null || modelName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(modelMapper.selectOne(new LambdaQueryWrapper<ModelEntity>()
                .eq(ModelEntity::getModelName, modelName)
                .isNull(ModelEntity::getDeletedAt)
                .last("LIMIT 1")));
    }

    public Optional<ModelEntity> findById(Integer id) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || id == null) {
            return Optional.empty();
        }

        LambdaQueryWrapper<ModelEntity> queryWrapper = new LambdaQueryWrapper<ModelEntity>()
                .eq(ModelEntity::getId, id)
                .isNull(ModelEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(modelMapper.selectOne(queryWrapper));
    }

    public long countModels(String keyword,
                            Collection<Integer> vendorIds,
                            Integer status,
                            Integer syncOfficial) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null) {
            return 0;
        }
        return modelMapper.selectCount(buildSearchWrapper(keyword, vendorIds, status, syncOfficial));
    }

    public List<ModelEntity> searchModels(String keyword,
                                          Collection<Integer> vendorIds,
                                          Integer status,
                                          Integer syncOfficial,
                                          int offset,
                                          int pageSize) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null) {
            return List.of();
        }

        return modelMapper.selectList(
                buildSearchWrapper(keyword, vendorIds, status, syncOfficial)
                        .orderByDesc(ModelEntity::getId)
                        .last("LIMIT " + offset + ", " + pageSize)
        );
    }

    public boolean existsByModelName(String modelName, Integer excludeModelId) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelName == null || modelName.isBlank()) {
            return false;
        }

        LambdaQueryWrapper<ModelEntity> queryWrapper = new LambdaQueryWrapper<ModelEntity>()
                .eq(ModelEntity::getModelName, modelName.trim())
                .isNull(ModelEntity::getDeletedAt);
        if (excludeModelId != null) {
            queryWrapper.ne(ModelEntity::getId, excludeModelId);
        }
        return modelMapper.selectCount(queryWrapper) > 0;
    }

    public void insert(ModelEntity modelEntity) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelEntity == null) {
            return;
        }
        modelMapper.insert(modelEntity);
    }

    public void update(ModelEntity modelEntity) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || modelEntity == null || modelEntity.getId() == null) {
            return;
        }

        LambdaUpdateWrapper<ModelEntity> updateWrapper = new LambdaUpdateWrapper<ModelEntity>()
                .eq(ModelEntity::getId, modelEntity.getId())
                .set(ModelEntity::getModelName, modelEntity.getModelName())
                .set(ModelEntity::getDescription, modelEntity.getDescription())
                .set(ModelEntity::getIcon, modelEntity.getIcon())
                .set(ModelEntity::getTags, modelEntity.getTags())
                .set(ModelEntity::getVendorId, modelEntity.getVendorId())
                .set(ModelEntity::getEndpoints, modelEntity.getEndpoints())
                .set(ModelEntity::getStatus, modelEntity.getStatus())
                .set(ModelEntity::getSyncOfficial, modelEntity.getSyncOfficial())
                .set(ModelEntity::getNameRule, modelEntity.getNameRule())
                .set(ModelEntity::getUpdatedTime, modelEntity.getUpdatedTime());
        modelMapper.update(null, updateWrapper);
    }

    public void softDelete(Integer id, LocalDateTime deletedAt) {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null || id == null || deletedAt == null) {
            return;
        }

        ModelEntity modelEntity = new ModelEntity();
        modelEntity.setId(id);
        modelEntity.setDeletedAt(deletedAt);
        modelMapper.updateById(modelEntity);
    }

    public Map<Integer, Long> countByVendor() {
        ModelMapper modelMapper = modelMapperProvider.getIfAvailable();
        if (modelMapper == null) {
            return Map.of();
        }

        List<Integer> vendorIds = modelMapper.selectList(new LambdaQueryWrapper<ModelEntity>()
                        .isNull(ModelEntity::getDeletedAt)
                        .isNotNull(ModelEntity::getVendorId))
                .stream()
                .map(ModelEntity::getVendorId)
                .toList();
        if (vendorIds.isEmpty()) {
            return Map.of();
        }

        return Collections.unmodifiableMap(vendorIds.stream()
                .collect(Collectors.groupingBy(vendorId -> vendorId, LinkedHashMap::new, Collectors.counting())));
    }

    private LambdaQueryWrapper<ModelEntity> buildSearchWrapper(String keyword,
                                                              Collection<Integer> vendorIds,
                                                              Integer status,
                                                              Integer syncOfficial) {
        LambdaQueryWrapper<ModelEntity> queryWrapper = new LambdaQueryWrapper<ModelEntity>()
                .isNull(ModelEntity::getDeletedAt);

        if (keyword != null && !keyword.isBlank()) {
            String trimmedKeyword = keyword.trim();
            queryWrapper.and(wrapper -> wrapper.like(ModelEntity::getModelName, trimmedKeyword)
                    .or()
                    .like(ModelEntity::getDescription, trimmedKeyword)
                    .or()
                    .like(ModelEntity::getTags, trimmedKeyword));
        }
        if (vendorIds != null) {
            if (vendorIds.isEmpty()) {
                queryWrapper.apply("1 = 0");
            } else {
                queryWrapper.in(ModelEntity::getVendorId, vendorIds);
            }
        }
        if (status != null) {
            queryWrapper.eq(ModelEntity::getStatus, status);
        }
        if (syncOfficial != null) {
            queryWrapper.eq(ModelEntity::getSyncOfficial, syncOfficial);
        }
        return queryWrapper;
    }
}
