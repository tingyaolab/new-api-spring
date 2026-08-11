package com.tingyao.ai.newapi.domain.systemtask.polling;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskPollingService;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskPollingSummary;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskPollingSystemTaskHandlerTest {

    @Test
    void schedulesOnlyWhenPollingEnabledAndUnfinishedTasksExist() {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setAsyncTaskPollIntervalSeconds(15);
        TaskRepository taskRepository = mock(TaskRepository.class);
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
        when(taskRepository.hasUnfinishedTask()).thenReturn(true);
        TaskPollingSystemTaskHandler handler = handler(properties, taskRepository, mock(TaskPollingService.class), mock(SystemTaskService.class));

        assertThat(handler.enabled()).isTrue();
        assertThat(handler.interval().toSeconds()).isEqualTo(15L);

        properties.getSystemTask().setAsyncTaskPollEnabled(false);
        assertThat(handler.enabled()).isFalse();
    }

    @Test
    void runsOnePollingPassAndFinishesSystemTask() {
        NewApiProperties properties = new NewApiProperties();
        TaskRepository taskRepository = mock(TaskRepository.class);
        TaskPollingService taskPollingService = mock(TaskPollingService.class);
        SystemTaskService systemTaskService = mock(SystemTaskService.class);
        TaskPollingSummary summary = new TaskPollingSummary();
        when(taskPollingService.pollOnce(org.mockito.ArgumentMatchers.any())).thenReturn(summary);
        TaskPollingSystemTaskHandler handler = handler(properties, taskRepository, taskPollingService, systemTaskService);

        handler.run(new SystemTaskExecutionContext(), task(), "runner-a");

        verify(systemTaskService).finishSucceeded("systask_poll", "runner-a", summary);
    }

    private TaskPollingSystemTaskHandler handler(NewApiProperties properties,
                                                 TaskRepository taskRepository,
                                                 TaskPollingService taskPollingService,
                                                 SystemTaskService systemTaskService) {
        return new TaskPollingSystemTaskHandler(
                properties,
                taskRepository,
                taskPollingService,
                systemTaskService,
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    private SystemTask task() {
        SystemTaskEntity entity = new SystemTaskEntity();
        entity.setId(1L);
        entity.setTaskId("systask_poll");
        entity.setType(SystemTaskConstants.TYPE_ASYNC_TASK_POLL);
        entity.setStatus(SystemTaskConstants.STATUS_RUNNING);
        entity.setPayload("");
        entity.setState("");
        entity.setResult("");
        entity.setError("");
        entity.setLockedBy("runner-a");
        entity.setCreatedAt(1000L);
        entity.setUpdatedAt(1000L);
        return new SystemTask(entity);
    }
}
