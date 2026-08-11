package com.tingyao.ai.newapi.domain.task.notification;

import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskNotificationService {

    private static final Logger log = LoggerFactory.getLogger(TaskNotificationService.class);

    private final TaskNotificationPublisher taskNotificationPublisher;

    public TaskNotificationService(TaskNotificationPublisher taskNotificationPublisher) {
        this.taskNotificationPublisher = taskNotificationPublisher;
    }

    public void publishTerminalEvent(TaskEntity task, TaskInfo taskInfo) {
        if (task == null || taskInfo == null || taskInfo.getStatus() == null || !taskInfo.getStatus().isTerminal()) {
            return;
        }
        try {
            taskNotificationPublisher.publish(buildEvent(task, taskInfo));
        } catch (RuntimeException exception) {
            log.warn("Task notification placeholder failed, taskId={}, reason={}",
                    task.getTaskId(), exception.getMessage());
        }
    }

    private TaskNotificationEvent buildEvent(TaskEntity task, TaskInfo taskInfo) {
        TaskNotificationEvent event = new TaskNotificationEvent();
        event.setEventType(resolveEventType(taskInfo));
        event.setTaskId(task.getTaskId());
        event.setUserId(task.getUserId());
        event.setPlatform(task.getPlatform());
        event.setAction(task.getAction());
        event.setStatus(task.getStatus());
        event.setProgress(task.getProgress());
        event.setResultUrl(taskInfo.getResultUrl());
        event.setFailReason(taskInfo.getFailReason());
        event.setCreatedAt(task.getCreatedAt());
        event.setUpdatedAt(task.getUpdatedAt());
        event.setFinishTime(task.getFinishTime());
        return event;
    }

    private String resolveEventType(TaskInfo taskInfo) {
        if (taskInfo.getStatus() == TaskStatus.SUCCESS) {
            return "task.succeeded";
        }
        String failReason = taskInfo.getFailReason();
        if (failReason != null) {
            String normalizedReason = failReason.toLowerCase();
            if (normalizedReason.contains("timed out") || normalizedReason.contains("timeout")) {
                return "task.timeout";
            }
        }
        return "task.failed";
    }
}
