package com.tingyao.ai.newapi.infrastructure.persistence.systemtask.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskLockLostException;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskLockEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.mapper.SystemTaskLockMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.mapper.SystemTaskMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
@Repository
public class SystemTaskRepository {

    private final ObjectProvider<SystemTaskMapper> systemTaskMapperProvider;
    private final ObjectProvider<SystemTaskLockMapper> systemTaskLockMapperProvider;

    public SystemTaskRepository(ObjectProvider<SystemTaskMapper> systemTaskMapperProvider,
                                ObjectProvider<SystemTaskLockMapper> systemTaskLockMapperProvider) {
        this.systemTaskMapperProvider = systemTaskMapperProvider;
        this.systemTaskLockMapperProvider = systemTaskLockMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return systemTaskMapperProvider.getIfAvailable() != null
                && systemTaskLockMapperProvider.getIfAvailable() != null;
    }

    public SystemTaskEntity insert(SystemTaskEntity taskEntity) {
        SystemTaskMapper systemTaskMapper = requireTaskMapper();
        systemTaskMapper.insert(taskEntity);
        return taskEntity;
    }

    public Optional<SystemTaskEntity> findByTaskId(String taskId) {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null || taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<SystemTaskEntity> queryWrapper = new LambdaQueryWrapper<SystemTaskEntity>()
                .eq(SystemTaskEntity::getTaskId, taskId)
                .last("LIMIT 1");
        return Optional.ofNullable(systemTaskMapper.selectOne(queryWrapper));
    }

    public Optional<SystemTaskEntity> findActiveByType(String taskType) {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null || taskType == null || taskType.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<SystemTaskEntity> queryWrapper = new LambdaQueryWrapper<SystemTaskEntity>()
                .eq(SystemTaskEntity::getType, taskType)
                .in(SystemTaskEntity::getStatus, SystemTaskConstants.STATUS_PENDING, SystemTaskConstants.STATUS_RUNNING)
                .orderByDesc(SystemTaskEntity::getId)
                .last("LIMIT 1");
        return Optional.ofNullable(systemTaskMapper.selectOne(queryWrapper));
    }

    public List<SystemTaskEntity> listTasks(int limit) {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null) {
            return List.of();
        }
        int normalizedLimit = Math.max(1, Math.min(limit <= 0 ? 20 : limit, 100));
        LambdaQueryWrapper<SystemTaskEntity> queryWrapper = new LambdaQueryWrapper<SystemTaskEntity>()
                .orderByDesc(SystemTaskEntity::getId)
                .last("LIMIT " + normalizedLimit);
        return systemTaskMapper.selectList(queryWrapper);
    }

    public Map<String, SystemTaskEntity> findEarliestPendingByTypes(List<String> taskTypes) {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null || taskTypes == null || taskTypes.isEmpty()) {
            return Map.of();
        }
        return indexByType(systemTaskMapper.selectEarliestPendingByTypes(taskTypes));
    }

    public Map<String, SystemTaskEntity> findLatestByTypes(List<String> taskTypes) {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null || taskTypes == null || taskTypes.isEmpty()) {
            return Map.of();
        }
        return indexByType(systemTaskMapper.selectLatestByTypes(taskTypes));
    }

    @Transactional
    public Optional<SystemTaskEntity> claimTask(Long id,
                                                String taskType,
                                                String runnerId,
                                                long now,
                                                long lockUntil) {
        SystemTaskMapper systemTaskMapper = requireTaskMapper();
        Optional<SystemTaskEntity> pendingTask = findPendingTask(id, taskType, systemTaskMapper);
        if (pendingTask.isEmpty()) {
            return Optional.empty();
        }

        LockAcquireResult lockAcquireResult = acquireTypeLock(taskType, pendingTask.get().getTaskId(),
                runnerId, now, lockUntil);
        if (!lockAcquireResult.isAcquired()) {
            return Optional.empty();
        }
        if (lockAcquireResult.getExpiredTaskId() != null
                && !lockAcquireResult.getExpiredTaskId().equals(pendingTask.get().getTaskId())) {
            markLeaseExpired(lockAcquireResult.getExpiredTaskId(), now);
        }

        int updatedRows = systemTaskMapper.markRunning(id, taskType, runnerId, now);
        if (updatedRows == 0) {
            releaseLock(pendingTask.get().getTaskId(), runnerId);
            return Optional.empty();
        }
        return findByTaskId(pendingTask.get().getTaskId());
    }

    public void updateState(String taskId, String runnerId, String state, long now) {
        int updatedRows = requireTaskMapper().updateStateIfLocked(taskId, runnerId, state, now);
        if (updatedRows == 0) {
            throw new SystemTaskLockLostException("system task lock lost");
        }
    }

    public void renewLock(String taskId, String runnerId, long now, long lockUntil) {
        int updatedRows = requireLockMapper().renewLock(taskId, runnerId, now, lockUntil);
        if (updatedRows == 0) {
            throw new SystemTaskLockLostException("system task lock lost");
        }
    }

    @Transactional
    public void finishTask(String taskId,
                           String runnerId,
                           String status,
                           String result,
                           String error,
                           long now) {
        int updatedRows = requireTaskMapper().finishIfLocked(taskId, runnerId, status, result, error, now);
        if (updatedRows == 0) {
            throw new SystemTaskLockLostException("system task lock lost");
        }
        releaseLock(taskId, runnerId);
    }

    @Transactional
    public void expireStaleLocks(long now) {
        SystemTaskLockMapper lockMapper = systemTaskLockMapperProvider.getIfAvailable();
        if (lockMapper == null) {
            return;
        }
        LambdaQueryWrapper<SystemTaskLockEntity> queryWrapper = new LambdaQueryWrapper<SystemTaskLockEntity>()
                .lt(SystemTaskLockEntity::getLockedUntil, now);
        List<SystemTaskLockEntity> expiredLocks = lockMapper.selectList(queryWrapper);
        for (SystemTaskLockEntity expiredLock : expiredLocks) {
            markLeaseExpired(expiredLock.getTaskId(), now);
            lockMapper.deleteHeldLock(expiredLock.getTaskId(), expiredLock.getLockedBy());
        }
    }

    public void releaseLock(String taskId, String runnerId) {
        SystemTaskLockMapper systemTaskLockMapper = systemTaskLockMapperProvider.getIfAvailable();
        if (systemTaskLockMapper != null) {
            systemTaskLockMapper.deleteHeldLock(taskId, runnerId);
        }
    }

    private Optional<SystemTaskEntity> findPendingTask(Long id, String taskType, SystemTaskMapper systemTaskMapper) {
        if (id == null || taskType == null || taskType.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<SystemTaskEntity> queryWrapper = new LambdaQueryWrapper<SystemTaskEntity>()
                .eq(SystemTaskEntity::getId, id)
                .eq(SystemTaskEntity::getType, taskType)
                .eq(SystemTaskEntity::getStatus, SystemTaskConstants.STATUS_PENDING)
                .last("LIMIT 1");
        return Optional.ofNullable(systemTaskMapper.selectOne(queryWrapper));
    }

    private LockAcquireResult acquireTypeLock(String taskType,
                                              String taskId,
                                              String runnerId,
                                              long now,
                                              long lockUntil) {
        SystemTaskLockMapper systemTaskLockMapper = requireLockMapper();
        SystemTaskLockEntity newLock = new SystemTaskLockEntity();
        newLock.setType(taskType);
        newLock.setTaskId(taskId);
        newLock.setLockedBy(runnerId);
        newLock.setLockedUntil(lockUntil);
        newLock.setUpdatedAt(now);
        try {
            systemTaskLockMapper.insert(newLock);
            return LockAcquireResult.acquired(null);
        } catch (DuplicateKeyException duplicateKeyException) {
            return tryTakeExpiredLock(systemTaskLockMapper, taskType, taskId, runnerId, now, lockUntil);
        }
    }

    private LockAcquireResult tryTakeExpiredLock(SystemTaskLockMapper systemTaskLockMapper,
                                                 String taskType,
                                                 String taskId,
                                                 String runnerId,
                                                 long now,
                                                 long lockUntil) {
        SystemTaskLockEntity existingLock = systemTaskLockMapper.selectById(taskType);
        if (existingLock == null || existingLock.getLockedUntil() == null || existingLock.getLockedUntil() >= now) {
            return LockAcquireResult.notAcquired();
        }
        int updatedRows = systemTaskLockMapper.updateExpiredLock(taskType, taskId, runnerId, now, lockUntil);
        if (updatedRows == 0) {
            return LockAcquireResult.notAcquired();
        }
        return LockAcquireResult.acquired(existingLock.getTaskId());
    }

    private void markLeaseExpired(String taskId, long now) {
        requireTaskMapper().markLeaseExpired(taskId, now);
    }

    private Map<String, SystemTaskEntity> indexByType(List<SystemTaskEntity> tasks) {
        Map<String, SystemTaskEntity> indexedTasks = new HashMap<>();
        for (SystemTaskEntity task : tasks) {
            indexedTasks.put(task.getType(), task);
        }
        return indexedTasks;
    }

    private SystemTaskMapper requireTaskMapper() {
        SystemTaskMapper systemTaskMapper = systemTaskMapperProvider.getIfAvailable();
        if (systemTaskMapper == null) {
            throw new IllegalStateException("system task mapper is unavailable");
        }
        return systemTaskMapper;
    }

    private SystemTaskLockMapper requireLockMapper() {
        SystemTaskLockMapper systemTaskLockMapper = systemTaskLockMapperProvider.getIfAvailable();
        if (systemTaskLockMapper == null) {
            throw new IllegalStateException("system task lock mapper is unavailable");
        }
        return systemTaskLockMapper;
    }

    private static class LockAcquireResult {

        private final boolean acquired;
        private final String expiredTaskId;

        private LockAcquireResult(boolean acquired, String expiredTaskId) {
            this.acquired = acquired;
            this.expiredTaskId = expiredTaskId;
        }

        private boolean isAcquired() {
            return acquired;
        }

        private String getExpiredTaskId() {
            return expiredTaskId;
        }

        private static LockAcquireResult acquired(String expiredTaskId) {
            return new LockAcquireResult(true, expiredTaskId);
        }

        private static LockAcquireResult notAcquired() {
            return new LockAcquireResult(false, null);
        }
    }
}
