package com.tingyao.ai.newapi.infrastructure.persistence.prefill.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.entity.PrefillGroupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.mapper.PrefillGroupMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class PrefillGroupRepository {

    private final ObjectProvider<PrefillGroupMapper> prefillGroupMapperProvider;

    public PrefillGroupRepository(ObjectProvider<PrefillGroupMapper> prefillGroupMapperProvider) {
        this.prefillGroupMapperProvider = prefillGroupMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return prefillGroupMapperProvider.getIfAvailable() != null;
    }

    /** 列表接口不分页，并按最后更新时间倒序返回。 */
    public List<PrefillGroupEntity> list(String groupType) {
        PrefillGroupMapper prefillGroupMapper = requireMapper();
        LambdaQueryWrapper<PrefillGroupEntity> queryWrapper = new LambdaQueryWrapper<PrefillGroupEntity>()
                .isNull(PrefillGroupEntity::getDeletedAt)
                .orderByDesc(PrefillGroupEntity::getUpdatedTime);
        if (groupType != null && !groupType.isEmpty()) {
            queryWrapper.eq(PrefillGroupEntity::getType, groupType);
        }
        return prefillGroupMapper.selectList(queryWrapper);
    }

    /** 名称在未删除的预填分组中保持唯一。 */
    public boolean existsByName(String name, Integer excludeId) {
        PrefillGroupMapper prefillGroupMapper = requireMapper();
        if (name == null || name.isEmpty()) {
            return false;
        }
        LambdaQueryWrapper<PrefillGroupEntity> queryWrapper = new LambdaQueryWrapper<PrefillGroupEntity>()
                .eq(PrefillGroupEntity::getName, name)
                .isNull(PrefillGroupEntity::getDeletedAt);
        if (excludeId != null) {
            queryWrapper.ne(PrefillGroupEntity::getId, excludeId);
        }
        return prefillGroupMapper.selectCount(queryWrapper) > 0;
    }

    public void insert(PrefillGroupEntity prefillGroupEntity) {
        requireMapper().insert(prefillGroupEntity);
    }

    /** 更新时显式设置全部字段，匹配 Go 的 DB.Save 语义。 */
    public void update(PrefillGroupEntity prefillGroupEntity) {
        if (prefillGroupEntity == null || prefillGroupEntity.getId() == null) {
            return;
        }
        LambdaUpdateWrapper<PrefillGroupEntity> updateWrapper = new LambdaUpdateWrapper<PrefillGroupEntity>()
                .eq(PrefillGroupEntity::getId, prefillGroupEntity.getId())
                .isNull(PrefillGroupEntity::getDeletedAt)
                .set(PrefillGroupEntity::getName, prefillGroupEntity.getName())
                .set(PrefillGroupEntity::getType, prefillGroupEntity.getType())
                .set(PrefillGroupEntity::getItems, prefillGroupEntity.getItems())
                .set(PrefillGroupEntity::getDescription, prefillGroupEntity.getDescription())
                .set(PrefillGroupEntity::getCreatedTime, prefillGroupEntity.getCreatedTime())
                .set(PrefillGroupEntity::getUpdatedTime, prefillGroupEntity.getUpdatedTime());
        requireMapper().update(null, updateWrapper);
    }

    /** 删除操作仅写入软删除时间。 */
    public void softDelete(Integer id, LocalDateTime deletedAt) {
        if (id == null || deletedAt == null) {
            return;
        }
        LambdaUpdateWrapper<PrefillGroupEntity> updateWrapper = new LambdaUpdateWrapper<PrefillGroupEntity>()
                .eq(PrefillGroupEntity::getId, id)
                .isNull(PrefillGroupEntity::getDeletedAt)
                .set(PrefillGroupEntity::getDeletedAt, deletedAt);
        requireMapper().update(null, updateWrapper);
    }

    private PrefillGroupMapper requireMapper() {
        PrefillGroupMapper prefillGroupMapper = prefillGroupMapperProvider.getIfAvailable();
        if (prefillGroupMapper == null) {
            throw new IllegalStateException("Prefill group persistence is unavailable");
        }
        return prefillGroupMapper;
    }
}
