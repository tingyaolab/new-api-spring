package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.content.TaskContentUrlBuilder;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.notification.TaskNotificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskStatusAdvanceServiceTest {

    private TaskRepository taskRepository;
    private TaskTerminalSettlementService taskTerminalSettlementService;
    private TaskNotificationService taskNotificationService;
    private TaskContentUrlBuilder taskContentUrlBuilder;
    private TaskStatusAdvanceService taskStatusAdvanceService;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        taskTerminalSettlementService = mock(TaskTerminalSettlementService.class);
        taskNotificationService = mock(TaskNotificationService.class);
        taskContentUrlBuilder = mock(TaskContentUrlBuilder.class);
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
        taskStatusAdvanceService = new TaskStatusAdvanceService(
                taskRepository,
                taskTerminalSettlementService,
                taskNotificationService,
                taskContentUrlBuilder,
                new TaskUpstreamResponseSanitizer(new ObjectMapper()),
                new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    @Test
    void advancesWithCompareAndSetAndPersistsTerminalFields() {
        TaskEntity task = task(TaskStatus.IN_PROGRESS);
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        taskInfo.setResultUrl("https://example.com/video.mp4");
        taskInfo.setRawData("{\"id\":\"upstream\"}".getBytes());
        when(taskRepository.updateWithStatus(task, TaskStatus.IN_PROGRESS)).thenReturn(true);

        boolean advanced = taskStatusAdvanceService.advance(task, taskInfo);

        assertThat(advanced).isTrue();
        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCESS.name());
        assertThat(task.getProgress()).isEqualTo("100%");
        assertThat(task.getFinishTime()).isEqualTo(1000L);
        assertThat(task.getPrivateData()).contains("https://example.com/video.mp4");
        assertThat(task.getData()).contains("upstream");
        verify(taskRepository).updateWithStatus(task, TaskStatus.IN_PROGRESS);
        verify(taskTerminalSettlementService).settleAfterTerminalTransition(task, taskInfo);
        verify(taskNotificationService).publishTerminalEvent(task, taskInfo);
    }

    @Test
    void storesVertexProxyUrlAndRedactsCompletedResponse() {
        TaskEntity task = task(TaskStatus.IN_PROGRESS);
        task.setPlatform("41");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        taskInfo.setResultUrl("data:video/mp4;base64,AAECAw");
        taskInfo.setRawData("""
                {"done":true,"response":{"videos":[{"bytesBase64Encoded":"secret-video","mimeType":"video/mp4"}]}}
                """.getBytes());
        when(taskContentUrlBuilder.buildVideoContentUrl("task_demo"))
                .thenReturn("https://api.example.com/v1/videos/task_demo/content");
        when(taskRepository.updateWithStatus(task, TaskStatus.IN_PROGRESS)).thenReturn(true);

        taskStatusAdvanceService.advance(task, taskInfo);

        assertThat(task.getPrivateData()).contains("https://api.example.com/v1/videos/task_demo/content")
                .doesNotContain("data:video");
        assertThat(task.getData()).doesNotContain("bytesBase64Encoded").doesNotContain("secret-video");
        verify(taskContentUrlBuilder).buildVideoContentUrl("task_demo");
    }

    @Test
    void ignoresAlreadyTerminalTask() {
        TaskEntity task = task(TaskStatus.FAILURE);
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);

        boolean advanced = taskStatusAdvanceService.advance(task, taskInfo);

        assertThat(advanced).isFalse();
        assertThat(task.getStatus()).isEqualTo(TaskStatus.FAILURE.name());
    }

    @Test
    void skipsTerminalSettlementWhenCompareAndSetLoses() {
        TaskEntity task = task(TaskStatus.IN_PROGRESS);
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.FAILURE);
        when(taskRepository.updateWithStatus(task, TaskStatus.IN_PROGRESS)).thenReturn(false);

        boolean advanced = taskStatusAdvanceService.advance(task, taskInfo);

        assertThat(advanced).isFalse();
        verify(taskTerminalSettlementService, never()).settleAfterTerminalTransition(task, taskInfo);
        verify(taskNotificationService, never()).publishTerminalEvent(task, taskInfo);
    }

    private TaskEntity task(TaskStatus status) {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId("task_demo");
        task.setStatus(status.name());
        task.setProgress("50%");
        task.setPrivateData("{}");
        return task;
    }
}
