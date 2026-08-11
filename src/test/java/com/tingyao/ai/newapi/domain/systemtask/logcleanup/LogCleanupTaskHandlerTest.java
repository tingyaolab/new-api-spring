package com.tingyao.ai.newapi.domain.systemtask.logcleanup;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupPayload;
import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupResult;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogCleanupTaskHandlerTest {

    private LogRepository logRepository;
    private SystemTaskService systemTaskService;
    private SystemTaskJsonService jsonService;
    private LogCleanupTaskHandler handler;

    @BeforeEach
    void setUp() {
        logRepository = mock(LogRepository.class);
        systemTaskService = mock(SystemTaskService.class);
        jsonService = new SystemTaskJsonService(new ObjectMapper());
        handler = new LogCleanupTaskHandler(logRepository, systemTaskService, jsonService);
    }

    @Test
    void runDeletesLogsInBatchesAndFinishesSucceeded() {
        SystemTask task = task(new LogCleanupPayload(1000L, 2));
        when(logRepository.countBefore(1000L)).thenReturn(3L, 0L);
        when(logRepository.deleteBatchBefore(1000L, 2)).thenReturn(2, 1);

        handler.run(new SystemTaskExecutionContext(), task, "runner-a");

        ArgumentCaptor<Object> resultCaptor = ArgumentCaptor.forClass(Object.class);
        verify(systemTaskService).finishSucceeded(eq("systask_test"), eq("runner-a"), resultCaptor.capture());
        assertThat(resultCaptor.getValue()).isInstanceOf(LogCleanupResult.class);
        assertThat(((LogCleanupResult) resultCaptor.getValue()).getDeletedCount()).isEqualTo(3L);
        verify(systemTaskService, never()).finishFailed(any(), any(), any());
    }

    @Test
    void runFailsWhenNoRowsCanBeDeleted() {
        SystemTask task = task(new LogCleanupPayload(1000L, 2));
        when(logRepository.countBefore(1000L)).thenReturn(3L);
        when(logRepository.deleteBatchBefore(1000L, 2)).thenReturn(0);

        handler.run(new SystemTaskExecutionContext(), task, "runner-a");

        verify(systemTaskService).finishFailed(eq("systask_test"), eq("runner-a"), eq("no log rows were deleted"));
        verify(systemTaskService, never()).finishSucceeded(any(), any(), any());
    }

    private SystemTask task(LogCleanupPayload payload) {
        SystemTaskEntity entity = new SystemTaskEntity();
        entity.setId(1L);
        entity.setTaskId("systask_test");
        entity.setType(SystemTaskConstants.TYPE_LOG_CLEANUP);
        entity.setStatus(SystemTaskConstants.STATUS_RUNNING);
        entity.setActiveKey(SystemTaskConstants.TYPE_LOG_CLEANUP);
        entity.setPayload(jsonService.writeJson(payload));
        entity.setState("");
        entity.setResult("");
        entity.setError("");
        entity.setLockedBy("runner-a");
        entity.setCreatedAt(100L);
        entity.setUpdatedAt(100L);
        return new SystemTask(entity);
    }
}
