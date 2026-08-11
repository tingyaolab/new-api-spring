package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.repository.SystemTaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemTaskServiceTest {

    private static final long NOW_SECONDS = 1000L;

    private SystemTaskRepository systemTaskRepository;
    private SystemTaskWakeupNotifier wakeupNotifier;
    private SystemTaskService systemTaskService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        systemTaskRepository = mock(SystemTaskRepository.class);
        wakeupNotifier = mock(SystemTaskWakeupNotifier.class);
        ObjectProvider<SystemTaskWakeupNotifier> wakeupNotifierProvider = mock(ObjectProvider.class);
        when(wakeupNotifierProvider.getIfAvailable()).thenReturn(wakeupNotifier);
        systemTaskService = new SystemTaskService(
                systemTaskRepository,
                new SystemTaskJsonService(new ObjectMapper()),
                Clock.fixed(Instant.ofEpochSecond(NOW_SECONDS), ZoneOffset.UTC),
                wakeupNotifierProvider);
        when(systemTaskRepository.isPersistenceAvailable()).thenReturn(true);
    }

    @Test
    void startLogCleanupRejectsMissingTimestamp() {
        assertThatThrownBy(() -> systemTaskService.startLogCleanupTask(0L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void enqueueReturnsExistingActiveTask() {
        SystemTaskEntity existingTask = taskEntity("systask_existing", SystemTaskConstants.STATUS_RUNNING);
        when(systemTaskRepository.findActiveByType(SystemTaskConstants.TYPE_LOG_CLEANUP))
                .thenReturn(Optional.of(existingTask));

        SystemTask task = systemTaskService.enqueue(SystemTaskConstants.TYPE_LOG_CLEANUP, null);

        assertThat(task.getTaskId()).isEqualTo("systask_existing");
        verify(systemTaskRepository, never()).insert(any());
        verify(wakeupNotifier, never()).wakeup();
    }

    @Test
    void enqueueCreatesPendingTaskAndWakesRunner() {
        when(systemTaskRepository.findActiveByType(SystemTaskConstants.TYPE_LOG_CLEANUP))
                .thenReturn(Optional.empty());
        when(systemTaskRepository.insert(any(SystemTaskEntity.class)))
                .thenAnswer(invocation -> {
                    SystemTaskEntity entity = invocation.getArgument(0);
                    entity.setId(1L);
                    return entity;
                });

        SystemTask task = systemTaskService.startLogCleanupTask(123L);

        assertThat(task.getTaskId()).startsWith("systask_");
        assertThat(task.getType()).isEqualTo(SystemTaskConstants.TYPE_LOG_CLEANUP);
        assertThat(task.getStatus()).isEqualTo(SystemTaskConstants.STATUS_PENDING);
        assertThat(task.getActiveKey()).isEqualTo(SystemTaskConstants.TYPE_LOG_CLEANUP);
        assertThat(task.getCreatedAt()).isEqualTo(NOW_SECONDS);
        verify(wakeupNotifier).wakeup();
    }

    private SystemTaskEntity taskEntity(String taskId, String status) {
        SystemTaskEntity entity = new SystemTaskEntity();
        entity.setId(1L);
        entity.setTaskId(taskId);
        entity.setType(SystemTaskConstants.TYPE_LOG_CLEANUP);
        entity.setStatus(status);
        entity.setActiveKey(SystemTaskConstants.TYPE_LOG_CLEANUP);
        entity.setPayload("");
        entity.setState("");
        entity.setResult("");
        entity.setError("");
        entity.setLockedBy("runner-a");
        entity.setCreatedAt(NOW_SECONDS);
        entity.setUpdatedAt(NOW_SECONDS);
        return entity;
    }
}
