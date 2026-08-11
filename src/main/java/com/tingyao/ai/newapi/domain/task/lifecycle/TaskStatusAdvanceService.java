package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.content.TaskContentUrlBuilder;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.task.notification.TaskNotificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;

@Service
public class TaskStatusAdvanceService {

    private final TaskRepository taskRepository;
    private final TaskTerminalSettlementService taskTerminalSettlementService;
    private final TaskNotificationService taskNotificationService;
    private final TaskContentUrlBuilder taskContentUrlBuilder;
    private final TaskUpstreamResponseSanitizer taskUpstreamResponseSanitizer;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TaskStatusAdvanceService(TaskRepository taskRepository,
                                    TaskTerminalSettlementService taskTerminalSettlementService,
                                    TaskNotificationService taskNotificationService,
                                    TaskContentUrlBuilder taskContentUrlBuilder,
                                    TaskUpstreamResponseSanitizer taskUpstreamResponseSanitizer,
                                    ObjectMapper objectMapper,
                                    Clock clock) {
        this.taskRepository = taskRepository;
        this.taskTerminalSettlementService = taskTerminalSettlementService;
        this.taskNotificationService = taskNotificationService;
        this.taskContentUrlBuilder = taskContentUrlBuilder;
        this.taskUpstreamResponseSanitizer = taskUpstreamResponseSanitizer;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public boolean advance(TaskEntity task, TaskInfo taskInfo) {
        if (task == null || task.getId() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task is required");
        }
        if (taskInfo == null || taskInfo.getStatus() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task status is required");
        }
        if (!taskRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task persistence is not available");
        }

        TaskStatus previousStatus = currentStatus(task);
        if (previousStatus.isTerminal()) {
            return false;
        }

        applyTaskInfo(task, taskInfo);
        // CAS 失败说明其他执行者已完成状态迁移，当前调用不得再进行资金操作。
        boolean advanced = taskRepository.updateWithStatus(task, previousStatus);
        if (advanced && taskInfo.getStatus().isTerminal()) {
            taskTerminalSettlementService.settleAfterTerminalTransition(task, taskInfo);
            taskNotificationService.publishTerminalEvent(task, taskInfo);
        }
        return advanced;
    }

    private TaskStatus currentStatus(TaskEntity task) {
        try {
            return TaskStatus.valueOf(task.getStatus());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Task has invalid current status");
        }
    }

    private void applyTaskInfo(TaskEntity task, TaskInfo taskInfo) {
        TaskStatus nextStatus = taskInfo.getStatus();
        task.setStatus(nextStatus.name());
        if (taskInfo.getProgress() != null && !taskInfo.getProgress().isBlank()) {
            task.setProgress(taskInfo.getProgress());
        } else if (nextStatus.isTerminal()) {
            task.setProgress("100%");
        }
        if (taskInfo.getFailReason() != null && !taskInfo.getFailReason().isBlank()) {
            task.setFailReason(taskInfo.getFailReason());
        }

        long now = clock.instant().getEpochSecond();
        if (nextStatus == TaskStatus.IN_PROGRESS && emptyTimestamp(task.getStartTime())) {
            task.setStartTime(now);
        }
        if (nextStatus.isTerminal() && emptyTimestamp(task.getFinishTime())) {
            task.setFinishTime(now);
        }
        if (taskInfo.getResultUrl() != null && !taskInfo.getResultUrl().isBlank()) {
            updateResultUrl(task, taskInfo.getResultUrl());
        } else if (nextStatus == TaskStatus.SUCCESS && isVertexTask(task)) {
            // Vertex 成功但未返回视频时，仍保留代理入口供内容访问时重查。
            updateResultUrl(task, "");
        }
        if (taskInfo.getRawData() != null) {
            task.setData(taskUpstreamResponseSanitizer.sanitize(taskInfo.getRawData()));
        }
        task.setUpdatedAt(now);
    }

    private boolean emptyTimestamp(Long timestamp) {
        return timestamp == null || timestamp <= 0L;
    }

    private void updateResultUrl(TaskEntity task, String resultUrl) {
        try {
            TaskPrivateData privateData = task.getPrivateData() == null || task.getPrivateData().isBlank()
                    ? new TaskPrivateData()
                    : objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
            String normalizedUrl = resultUrl == null ? "" : resultUrl.trim();
            if (isVertexTask(task) && (normalizedUrl.isEmpty() || normalizedUrl.startsWith("data:"))) {
                // Go 不将大型 Vertex data URI 写入对外任务结果。
                normalizedUrl = taskContentUrlBuilder.buildVideoContentUrl(task.getTaskId());
            }
            privateData.setResultUrl(normalizedUrl);
            task.setPrivateData(objectMapper.writeValueAsString(privateData));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Task private data is invalid");
        }
    }

    private boolean isVertexTask(TaskEntity task) {
        return task != null && String.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(task.getPlatform());
    }
}
