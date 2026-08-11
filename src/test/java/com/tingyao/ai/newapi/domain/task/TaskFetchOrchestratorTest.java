package com.tingyao.ai.newapi.domain.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshResult;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.web.dto.task.TaskResponseView;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import com.tingyao.ai.newapi.web.dto.task.VideoGenerationFetchView;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskFetchOrchestratorTest {

    private TaskRepository taskRepository;
    private TaskFetchRefreshService taskFetchRefreshService;
    private TaskFetchOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        taskFetchRefreshService = mock(TaskFetchRefreshService.class);
        orchestrator = new TaskFetchOrchestrator(
                taskRepository,
                new TaskAdapterRegistry(List.of(new DemoTaskAdapter())),
                new TaskResponseConverter(),
                taskFetchRefreshService,
                new ObjectMapper());
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
    }

    @Test
    void fetchGenericVideoReturnsUserOwnedTask() {
        TaskEntity task = taskEntity();
        when(taskRepository.findByTaskId(7, "task_demo")).thenReturn(Optional.of(task));
        when(taskFetchRefreshService.refreshWithResultIfSupported(task)).thenReturn(TaskFetchRefreshResult.skipped(task));

        TaskResponseView<?> response = orchestrator.fetchGenericVideo(tokenContext(), " task_demo ");

        assertThat(response.getCode()).isEqualTo("success");
        assertThat(response.getMessage()).isEmpty();
        TaskView data = (TaskView) response.getData();
        assertThat(data.getTaskId()).isEqualTo("task_demo");
        assertThat(data.getChannelId()).isEqualTo(88);
        assertThat(data.getQuota()).isEqualTo(100);
        verify(taskFetchRefreshService).refreshWithResultIfSupported(task);
    }

    @Test
    void fetchGenericVideoReturnsRealtimeGenerationViewWhenRefreshSucceeds() {
        TaskEntity task = taskEntity();
        task.setStatus(TaskStatus.SUCCESS.name());
        task.setPrivateData("{\"result_url\":\"data:video/webm;base64,dmlkZW8=\"}");
        byte[] responseBody = """
                {"done":true,"response":{"videos":[{"mimeType":"video/webm","bytesBase64Encoded":"dmlkZW8="}]}}
                """.getBytes(StandardCharsets.UTF_8);
        when(taskRepository.findByTaskId(7, "task_demo")).thenReturn(Optional.of(task));
        when(taskFetchRefreshService.refreshWithResultIfSupported(task))
                .thenReturn(TaskFetchRefreshResult.refreshed(task, responseBody));

        TaskResponseView<?> response = orchestrator.fetchGenericVideo(tokenContext(), "task_demo");

        VideoGenerationFetchView data = (VideoGenerationFetchView) response.getData();
        assertThat(data.getTaskId()).isEqualTo("task_demo");
        assertThat(data.getStatus()).isEqualTo("succeeded");
        assertThat(data.getFormat()).isEqualTo("video/webm");
        assertThat(data.getUrl()).isEqualTo("data:video/webm;base64,dmlkZW8=");
    }

    @Test
    void fetchOpenAiVideoDelegatesToAdapterConverter() {
        TaskEntity task = taskEntity();
        when(taskRepository.findByTaskId(7, "task_demo")).thenReturn(Optional.of(task));

        byte[] responseBody = orchestrator.fetchOpenAiVideo(tokenContext(), "task_demo");

        assertThat(new String(responseBody, StandardCharsets.UTF_8)).contains("\"id\":\"task_demo\"");
        verify(taskFetchRefreshService).refreshIfSupported(task);
    }

    @Test
    void fetchOpenAiVideoReturnsClearPlaceholderWithoutAdapter() {
        TaskFetchOrchestrator placeholderOrchestrator = new TaskFetchOrchestrator(
                taskRepository,
                new TaskAdapterRegistry(List.of()),
                new TaskResponseConverter(),
                taskFetchRefreshService,
                new ObjectMapper());
        when(taskRepository.findByTaskId(7, "task_demo")).thenReturn(Optional.of(taskEntity()));

        assertThatThrownBy(() -> placeholderOrchestrator.fetchOpenAiVideo(tokenContext(), "task_demo"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_IMPLEMENTED));
    }

    @Test
    void fetchRejectsMissingTask() {
        when(taskRepository.findByTaskId(7, "task_missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orchestrator.fetchGenericVideo(tokenContext(), "task_missing"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_ARGUMENT));
    }

    @Test
    void fetchRejectsMissingTokenContext() {
        assertThatThrownBy(() -> orchestrator.fetchGenericVideo(null, "task_demo"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    private TokenContext tokenContext() {
        return new TokenContext(
                1,
                7,
                "test-token",
                100,
                0,
                false,
                false,
                "",
                "default",
                "",
                false,
                null,
                -1L,
                false);
    }

    private TaskEntity taskEntity() {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId("task_demo");
        task.setPlatform("demo");
        task.setUserId(7);
        task.setGroup("default");
        task.setChannelId(88);
        task.setQuota(100);
        task.setAction("generate");
        task.setStatus(TaskStatus.SUCCESS.name());
        task.setFailReason("");
        task.setSubmitTime(1000L);
        task.setStartTime(1001L);
        task.setFinishTime(1002L);
        task.setProgress("100%");
        task.setProperties("{}");
        task.setData("{}");
        return task;
    }

    private static class DemoTaskAdapter implements TaskAdapter {

        @Override
        public String platform() {
            return "demo";
        }

        @Override
        public byte[] convertToOpenAiVideo(TaskEntity task) {
            return ("{\"id\":\"" + task.getTaskId() + "\",\"object\":\"video\"}")
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
}
