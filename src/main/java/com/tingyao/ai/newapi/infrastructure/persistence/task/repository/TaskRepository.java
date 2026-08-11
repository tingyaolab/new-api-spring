package com.tingyao.ai.newapi.infrastructure.persistence.task.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.domain.task.TaskQueryCriteria;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.mapper.TaskMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class TaskRepository {

    private final ObjectProvider<TaskMapper> taskMapperProvider;

    public TaskRepository(ObjectProvider<TaskMapper> taskMapperProvider) {
        this.taskMapperProvider = taskMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return taskMapperProvider.getIfAvailable() != null;
    }

    public TaskEntity insert(TaskEntity taskEntity) {
        requireMapper().insert(taskEntity);
        return taskEntity;
    }

    public long count(TaskQueryCriteria criteria) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(wrapper(criteria));
    }

    public List<TaskEntity> search(TaskQueryCriteria criteria, int offset, int limit) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        int normalizedOffset = Math.max(0, offset);
        int normalizedLimit = Math.max(1, Math.min(limit, 100));
        LambdaQueryWrapper<TaskEntity> queryWrapper = wrapper(criteria)
                .orderByDesc(TaskEntity::getId)
                .last("LIMIT " + normalizedOffset + ", " + normalizedLimit);
        return mapper.selectList(queryWrapper);
    }

    public Optional<TaskEntity> findByTaskId(String taskId) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null || taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<TaskEntity> queryWrapper = new LambdaQueryWrapper<TaskEntity>()
                .eq(TaskEntity::getTaskId, taskId)
                .last("LIMIT 1");
        return Optional.ofNullable(mapper.selectOne(queryWrapper));
    }

    public Optional<TaskEntity> findByTaskId(Integer ownerId, String taskId) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null || ownerId == null || taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<TaskEntity> queryWrapper = new LambdaQueryWrapper<TaskEntity>()
                .eq(TaskEntity::getUserId, ownerId)
                .eq(TaskEntity::getTaskId, taskId)
                .last("LIMIT 1");
        return Optional.ofNullable(mapper.selectOne(queryWrapper));
    }

    public List<TaskEntity> findUnfinishedTasks(int limit) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        int normalizedLimit = Math.max(1, Math.min(limit <= 0 ? 1000 : limit, 5000));
        LambdaQueryWrapper<TaskEntity> queryWrapper = new LambdaQueryWrapper<TaskEntity>()
                .ne(TaskEntity::getProgress, "100%")
                .notIn(TaskEntity::getStatus, TaskStatus.FAILURE.name(), TaskStatus.SUCCESS.name())
                .orderByAsc(TaskEntity::getId)
                .last("LIMIT " + normalizedLimit);
        return mapper.selectList(queryWrapper);
    }

    public List<TaskEntity> findTimedOutUnfinishedTasks(long cutoffTimestamp, int limit) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null || cutoffTimestamp <= 0) {
            return List.of();
        }
        int normalizedLimit = Math.max(1, Math.min(limit, 100));
        LambdaQueryWrapper<TaskEntity> queryWrapper = new LambdaQueryWrapper<TaskEntity>()
                .ne(TaskEntity::getProgress, "100%")
                .notIn(TaskEntity::getStatus, TaskStatus.FAILURE.name(), TaskStatus.SUCCESS.name())
                .lt(TaskEntity::getSubmitTime, cutoffTimestamp)
                .orderByAsc(TaskEntity::getSubmitTime)
                .last("LIMIT " + normalizedLimit);
        return mapper.selectList(queryWrapper);
    }

    public boolean hasUnfinishedTask() {
        return !findUnfinishedTasks(1).isEmpty();
    }

    public boolean updateWithStatus(TaskEntity taskEntity, TaskStatus expectedStatus) {
        if (taskEntity == null || taskEntity.getId() == null || expectedStatus == null) {
            return false;
        }
        LambdaUpdateWrapper<TaskEntity> updateWrapper = new LambdaUpdateWrapper<TaskEntity>()
                .eq(TaskEntity::getId, taskEntity.getId())
                .eq(TaskEntity::getStatus, expectedStatus.name());
        int updatedRows = requireMapper().update(taskEntity, updateWrapper);
        return updatedRows > 0;
    }

    public boolean updateQuota(Long taskId, int quota) {
        TaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null || taskId == null || quota < 0) {
            return false;
        }
        return mapper.update(null, new LambdaUpdateWrapper<TaskEntity>()
                .eq(TaskEntity::getId, taskId)
                .set(TaskEntity::getQuota, quota)) > 0;
    }

    private LambdaQueryWrapper<TaskEntity> wrapper(TaskQueryCriteria criteria) {
        LambdaQueryWrapper<TaskEntity> query = new LambdaQueryWrapper<>();
        if (criteria.getOwnerId() != null) {
            query.eq(TaskEntity::getUserId, criteria.getOwnerId());
        }
        if (criteria.getPlatform() != null) {
            query.eq(TaskEntity::getPlatform, criteria.getPlatform());
        }
        if (criteria.getTaskId() != null) {
            query.eq(TaskEntity::getTaskId, criteria.getTaskId());
        }
        if (criteria.getStatus() != null) {
            query.eq(TaskEntity::getStatus, criteria.getStatus());
        }
        if (criteria.getAction() != null) {
            query.eq(TaskEntity::getAction, criteria.getAction());
        }
        if (criteria.getChannelId() != null) {
            query.eq(TaskEntity::getChannelId, criteria.getChannelId());
        }
        if (criteria.getStartTimestamp() != null) {
            query.ge(TaskEntity::getSubmitTime, criteria.getStartTimestamp());
        }
        if (criteria.getEndTimestamp() != null) {
            query.le(TaskEntity::getSubmitTime, criteria.getEndTimestamp());
        }
        return query;
    }

    private TaskMapper requireMapper() {
        TaskMapper taskMapper = taskMapperProvider.getIfAvailable();
        if (taskMapper == null) {
            throw new IllegalStateException("task mapper is unavailable");
        }
        return taskMapper;
    }
}
