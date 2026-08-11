package com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.entity.SystemInstanceEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.mapper.SystemInstanceMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class SystemInstanceRepository {

    private final ObjectProvider<SystemInstanceMapper> mapperProvider;

    public SystemInstanceRepository(ObjectProvider<SystemInstanceMapper> mapperProvider) {
        this.mapperProvider = mapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return mapperProvider.getIfAvailable() != null;
    }

    public void upsert(SystemInstanceEntity instance) {
        // 本地无数据库时保留启动能力
        SystemInstanceMapper mapper = mapperProvider.getIfAvailable();
        if (mapper == null || instance == null) {
            return;
        }
        mapper.upsertInstance(instance);
    }

    public List<SystemInstanceEntity> listInstances() {
        SystemInstanceMapper mapper = mapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        // Go 列表按最近心跳倒序
        LambdaQueryWrapper<SystemInstanceEntity> queryWrapper = new LambdaQueryWrapper<SystemInstanceEntity>()
                .orderByDesc(SystemInstanceEntity::getLastSeenAt);
        return mapper.selectList(queryWrapper);
    }

    public long deleteStaleInstances(long staleBefore) {
        SystemInstanceMapper mapper = mapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0L;
        }
        // staleBefore 已由领域层按 Go 阈值计算
        LambdaQueryWrapper<SystemInstanceEntity> queryWrapper = new LambdaQueryWrapper<SystemInstanceEntity>()
                .lt(SystemInstanceEntity::getLastSeenAt, staleBefore);
        return mapper.delete(queryWrapper);
    }

    public boolean deleteStaleInstance(String nodeName, long staleBefore) {
        SystemInstanceMapper mapper = mapperProvider.getIfAvailable();
        if (mapper == null || nodeName == null || nodeName.isBlank()) {
            return false;
        }
        // 在线实例不能被该接口删除
        LambdaQueryWrapper<SystemInstanceEntity> queryWrapper = new LambdaQueryWrapper<SystemInstanceEntity>()
                .eq(SystemInstanceEntity::getNodeName, nodeName)
                .lt(SystemInstanceEntity::getLastSeenAt, staleBefore);
        return mapper.delete(queryWrapper) > 0;
    }
}
