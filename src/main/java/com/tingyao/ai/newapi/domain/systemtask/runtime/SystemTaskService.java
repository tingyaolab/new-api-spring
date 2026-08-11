package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupPayload;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskEnqueueResult;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.repository.SystemTaskRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
@Service
public class SystemTaskService {

    private static final String TASK_ID_PREFIX = "systask_";
    private static final String RANDOM_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int RANDOM_LENGTH = 32;

    private final SystemTaskRepository systemTaskRepository;
    private final SystemTaskJsonService jsonService;
    private final Clock clock;
    private final ObjectProvider<SystemTaskWakeupNotifier> wakeupNotifierProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public SystemTaskService(SystemTaskRepository systemTaskRepository,
                             SystemTaskJsonService jsonService,
                             Clock clock,
                             ObjectProvider<SystemTaskWakeupNotifier> wakeupNotifierProvider) {
        this.systemTaskRepository = systemTaskRepository;
        this.jsonService = jsonService;
        this.clock = clock;
        this.wakeupNotifierProvider = wakeupNotifierProvider;
    }

    public boolean isPersistenceAvailable() {
        return systemTaskRepository.isPersistenceAvailable();
    }

    public SystemTask startLogCleanupTask(long targetTimestamp) {
        if (targetTimestamp <= 0L) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "target timestamp is required");
        }
        LogCleanupPayload payload = new LogCleanupPayload(targetTimestamp, LogCleanupPayload.DEFAULT_BATCH_SIZE);
        return enqueue(SystemTaskConstants.TYPE_LOG_CLEANUP, payload);
    }

    public SystemTask enqueue(String taskType, Object payload) {
        return enqueueWithStatus(taskType, payload).getTask();
    }

    public SystemTaskEnqueueResult enqueueWithStatus(String taskType, Object payload) {
        validateTaskType(taskType);
        if (!isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "System task persistence is unavailable");
        }
        Optional<SystemTaskEntity> activeTask = systemTaskRepository.findActiveByType(taskType);
        if (activeTask.isPresent()) {
            return new SystemTaskEnqueueResult(new SystemTask(activeTask.get()), false);
        }
        try {
            SystemTaskEntity taskEntity = buildPendingTask(taskType, payload);
            SystemTask task = new SystemTask(systemTaskRepository.insert(taskEntity));
            notifyRunner();
            return new SystemTaskEnqueueResult(task, true);
        } catch (DuplicateKeyException duplicateKeyException) {
            return systemTaskRepository.findActiveByType(taskType)
                    .map(task -> new SystemTaskEnqueueResult(new SystemTask(task), false))
                    .orElseThrow(() -> duplicateKeyException);
        }
    }

    public List<SystemTask> listTasks(int limit) {
        return systemTaskRepository.listTasks(limit).stream()
                .map(SystemTask::new)
                .toList();
    }

    public Optional<SystemTask> findActiveByType(String taskType) {
        return systemTaskRepository.findActiveByType(taskType).map(SystemTask::new);
    }

    public Optional<SystemTask> findByTaskId(String taskId) {
        return systemTaskRepository.findByTaskId(taskId).map(SystemTask::new);
    }

    public void updateState(String taskId, String runnerId, Object state) {
        systemTaskRepository.updateState(taskId, runnerId, jsonService.writeJson(state), nowSeconds());
    }

    public void finishSucceeded(String taskId, String runnerId, Object result) {
        systemTaskRepository.finishTask(taskId,
                runnerId,
                SystemTaskConstants.STATUS_SUCCEEDED,
                jsonService.writeJson(result),
                "",
                nowSeconds());
    }

    public void finishFailed(String taskId, String runnerId, String errorMessage) {
        systemTaskRepository.finishTask(taskId,
                runnerId,
                SystemTaskConstants.STATUS_FAILED,
                "",
                errorMessage == null ? "" : errorMessage,
                nowSeconds());
    }

    public long nowSeconds() {
        return clock.instant().getEpochSecond();
    }

    private SystemTaskEntity buildPendingTask(String taskType, Object payload) {
        long now = nowSeconds();
        SystemTaskEntity taskEntity = new SystemTaskEntity();
        taskEntity.setTaskId(generateTaskId());
        taskEntity.setType(taskType);
        taskEntity.setStatus(SystemTaskConstants.STATUS_PENDING);
        taskEntity.setActiveKey(taskType);
        taskEntity.setPayload(jsonService.writeJson(payload));
        taskEntity.setState("");
        taskEntity.setResult("");
        taskEntity.setError("");
        taskEntity.setLockedBy("");
        taskEntity.setCreatedAt(now);
        taskEntity.setUpdatedAt(now);
        return taskEntity;
    }

    private String generateTaskId() {
        StringBuilder builder = new StringBuilder(TASK_ID_PREFIX.length() + RANDOM_LENGTH);
        builder.append(TASK_ID_PREFIX);
        for (int index = 0; index < RANDOM_LENGTH; index++) {
            builder.append(RANDOM_CHARS.charAt(secureRandom.nextInt(RANDOM_CHARS.length())));
        }
        return builder.toString();
    }

    private void validateTaskType(String taskType) {
        if (taskType == null || taskType.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "task type is required");
        }
    }

    private void notifyRunner() {
        SystemTaskWakeupNotifier wakeupNotifier = wakeupNotifierProvider.getIfAvailable();
        if (wakeupNotifier != null) {
            wakeupNotifier.wakeup();
        }
    }
}
