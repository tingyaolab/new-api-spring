package com.tingyao.ai.newapi.domain.task.notification;

import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TaskNotificationServiceTest {

    @Test
    void publishesStableTerminalEvent() {
        TaskNotificationPublisher publisher = mock(TaskNotificationPublisher.class);
        TaskNotificationService service = new TaskNotificationService(publisher);
        TaskEntity task = task();
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        taskInfo.setResultUrl("https://example.com/video.mp4");

        service.publishTerminalEvent(task, taskInfo);

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(TaskNotificationEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        TaskNotificationEvent event = eventCaptor.getValue();
        assertThat(event.getEventType()).isEqualTo("task.succeeded");
        assertThat(event.getTaskId()).isEqualTo("task_demo");
        assertThat(event.getResultUrl()).isEqualTo("https://example.com/video.mp4");
    }

    @Test
    void swallowsPublisherFailure() {
        TaskNotificationPublisher publisher = mock(TaskNotificationPublisher.class);
        doThrow(new RuntimeException("boom")).when(publisher).publish(org.mockito.ArgumentMatchers.any());
        TaskNotificationService service = new TaskNotificationService(publisher);
        TaskEntity task = task();
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.FAILURE);
        taskInfo.setFailReason("upstream error");

        service.publishTerminalEvent(task, taskInfo);
    }

    private TaskEntity task() {
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_demo");
        task.setUserId(1001);
        task.setPlatform("kling");
        task.setAction("generate");
        task.setStatus(TaskStatus.SUCCESS.name());
        task.setProgress("100%");
        task.setCreatedAt(1L);
        task.setUpdatedAt(2L);
        task.setFinishTime(3L);
        return task;
    }
}
