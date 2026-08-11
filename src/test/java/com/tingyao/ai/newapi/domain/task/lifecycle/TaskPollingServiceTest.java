package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskPollingServiceTest {

    private TaskRepository taskRepository;
    private TaskStatusAdvanceService taskStatusAdvanceService;
    private TaskFetchRefreshService taskFetchRefreshService;
    private TaskPollingService taskPollingService;

    @BeforeEach
    void setUp() {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setAsyncTaskTimeoutMinutes(60);
        properties.getSystemTask().setAsyncTaskPollQueryLimit(1000);
        taskRepository = mock(TaskRepository.class);
        taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        taskFetchRefreshService = mock(TaskFetchRefreshService.class);
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
        taskPollingService = new TaskPollingService(
                properties,
                taskRepository,
                new TaskAdapterRegistry(List.of()),
                taskStatusAdvanceService,
                taskFetchRefreshService,
                new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(10_000L), ZoneOffset.UTC));
    }

    @Test
    void sweepsTimeoutsBeforeSkippingUnavailablePlatform() {
        TaskEntity timedOutTask = task("task_timeout", "demo");
        TaskEntity pendingTask = task("task_pending", "demo");
        when(taskRepository.findTimedOutUnfinishedTasks(6_400L, 100)).thenReturn(List.of(timedOutTask));
        when(taskRepository.findUnfinishedTasks(1000)).thenReturn(List.of(pendingTask));
        when(taskStatusAdvanceService.advance(any(TaskEntity.class), any())).thenReturn(true);

        TaskPollingSummary summary = taskPollingService.pollOnce(null);

        assertThat(summary.getTimedOutTasks()).isEqualTo(1);
        assertThat(summary.getUnfinishedTasks()).isEqualTo(1);
        assertThat(summary.getSkippedTasks()).isEqualTo(1);
        verify(taskStatusAdvanceService).advance(org.mockito.ArgumentMatchers.eq(timedOutTask), any());
    }

    @Test
    void marksLegacyTimeoutToSkipAutomaticRefund() {
        TaskEntity legacyTask = task("task_legacy", "demo");
        legacyTask.setSubmitTime(1_740_182_399L);
        when(taskRepository.findTimedOutUnfinishedTasks(6_400L, 100)).thenReturn(List.of(legacyTask));
        when(taskRepository.findUnfinishedTasks(1000)).thenReturn(List.of());
        when(taskStatusAdvanceService.advance(any(TaskEntity.class), any())).thenReturn(true);

        taskPollingService.pollOnce(null);

        verify(taskStatusAdvanceService).advance(
                org.mockito.ArgumentMatchers.eq(legacyTask),
                argThat(taskInfo -> taskInfo.isSkipFailureRefund()
                        && taskInfo.getFailReason().contains("refund was skipped")));
    }

    @Test
    void doesNotSweepWhenTimeoutIsDisabled() {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setAsyncTaskTimeoutMinutes(0);
        TaskPollingService disabledTimeoutService = new TaskPollingService(
                properties,
                taskRepository,
                new TaskAdapterRegistry(List.of()),
                taskStatusAdvanceService,
                taskFetchRefreshService,
                new ObjectMapper(),
                Clock.systemUTC());
        when(taskRepository.findUnfinishedTasks(1000)).thenReturn(List.of());

        TaskPollingSummary summary = disabledTimeoutService.pollOnce(null);

        assertThat(summary.getTimedOutTasks()).isZero();
    }

    @Test
    void pollsVertexTasksThroughChannelAwareRefreshService() {
        TaskEntity vertexTask = task("task_vertex", "41");
        when(taskRepository.findTimedOutUnfinishedTasks(6_400L, 100)).thenReturn(List.of());
        when(taskRepository.findUnfinishedTasks(1000)).thenReturn(List.of(vertexTask));

        TaskPollingSummary summary = taskPollingService.pollOnce(null);

        verify(taskFetchRefreshService).refreshForPolling(vertexTask);
        assertThat(summary.getPlatformsScanned()).isEqualTo(1);
        assertThat(summary.getFailedTasks()).isZero();
    }

    private TaskEntity task(String taskId, String platform) {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId(taskId);
        task.setPlatform(platform);
        task.setStatus(TaskStatus.QUEUED.name());
        task.setProgress("0%");
        return task;
    }
}
