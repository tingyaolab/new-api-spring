package com.tingyao.ai.newapi.domain.task.content;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshResult;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskContentProxyServiceTest {

    private TaskRepository taskRepository;
    private TaskContentProxyService taskContentProxyService;
    private TaskContentRemoteRequestResolver remoteRequestResolver;
    private SsrfProtectedRemoteContentClient remoteContentClient;
    private TaskFetchRefreshService taskFetchRefreshService;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        remoteRequestResolver = mock(TaskContentRemoteRequestResolver.class);
        remoteContentClient = mock(SsrfProtectedRemoteContentClient.class);
        taskFetchRefreshService = mock(TaskFetchRefreshService.class);
        taskContentProxyService = new TaskContentProxyService(taskRepository, new ObjectMapper(),
                remoteRequestResolver, remoteContentClient, taskFetchRefreshService);
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
    }

    @Test
    void rejectsOwnedCompletedTaskWhenVideoUrlIsMissing() {
        when(taskRepository.findByTaskId(7, "task_demo")).thenReturn(Optional.of(successTask()));

        assertThatThrownBy(() -> taskContentProxyService.loadContent(7, " task_demo "))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.BAD_GATEWAY));
    }

    @Test
    void rejectsTaskOutsideCurrentUserOwnership() {
        when(taskRepository.findByTaskId(7, "task_other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskContentProxyService.loadContent(7, "task_other"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void rejectsUnfinishedTask() {
        TaskEntity task = successTask();
        task.setStatus(TaskStatus.IN_PROGRESS.name());
        when(taskRepository.findByTaskId(7, "task_pending")).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> taskContentProxyService.loadContent(7, "task_pending"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_ARGUMENT);
                    assertThat(exception.getMessage()).contains("IN_PROGRESS");
                });
    }

    @Test
    void rejectsMissingAuthentication() {
        assertThatThrownBy(() -> taskContentProxyService.loadContent(null, "task_demo"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    private TaskEntity successTask() {
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_demo");
        task.setUserId(7);
        task.setStatus(TaskStatus.SUCCESS.name());
        return task;
    }

    @Test
    void decodesCompletedTaskDataUri() {
        TaskEntity task = successTask();
        task.setPrivateData("{\"result_url\":\"data:video/mp4;base64,AAECAw\"}");
        when(taskRepository.findByTaskId(7, "task_data")).thenReturn(Optional.of(task));

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_data");

        assertThat(payload.getContentType()).isEqualTo("video/mp4");
        assertThat(payload.getContent()).containsExactly(0, 1, 2, 3);
    }

    @Test
    void reloadsVertexVideoForCompletedProxyUrl() {
        TaskEntity task = successTask();
        task.setPlatform("41");
        task.setPrivateData("{\"result_url\":\"/v1/videos/task_vertex/content\",\"upstream_task_id\":\"operation\"}");
        task.setTaskId("task_vertex");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        taskInfo.setResultUrl("data:video/mp4;base64,AAECAw");
        when(taskRepository.findByTaskId(7, "task_vertex")).thenReturn(Optional.of(task));
        when(remoteRequestResolver.isVertexTask(task)).thenReturn(true);
        when(taskFetchRefreshService.refreshWithResultForPolling(task))
                .thenReturn(TaskFetchRefreshResult.refreshed(task, new byte[0], taskInfo));

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_vertex");

        assertThat(payload.getContentType()).isEqualTo("video/mp4");
        assertThat(payload.getContent()).containsExactly(0, 1, 2, 3);
        verify(taskFetchRefreshService).refreshWithResultForPolling(task);
    }

    @Test
    void loadsPersistedVertexVideoBeforeRefreshingOperation() {
        TaskEntity task = successTask();
        task.setPlatform("41");
        task.setTaskId("task_vertex_persisted");
        task.setPrivateData("{\"result_url\":\"/v1/videos/task_vertex_persisted/content\"}");
        task.setData("""
                {"response":{"videos":[{"mimeType":"video/webm","bytesBase64Encoded":"AAECAw"}]}}
                """);
        when(taskRepository.findByTaskId(7, "task_vertex_persisted")).thenReturn(Optional.of(task));
        when(remoteRequestResolver.isVertexTask(task)).thenReturn(true);

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_vertex_persisted");

        assertThat(payload.getContentType()).isEqualTo("video/webm");
        assertThat(payload.getContent()).containsExactly(0, 1, 2, 3);
        verify(taskFetchRefreshService, never()).refreshWithResultForPolling(task);
    }

    @Test
    void fallsBackToRefreshedVertexRawResponseWhenParsedResultHasNoContent() {
        TaskEntity task = successTask();
        task.setPlatform("41");
        task.setTaskId("task_vertex_refreshed");
        task.setPrivateData("{\"result_url\":\"/v1/videos/task_vertex_refreshed/content\"}");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        byte[] responseBody = """
                {"done":true,"response":{"bytesBase64Encoded":"AAECAw","encoding":"mp4"}}
                """.getBytes();
        when(taskRepository.findByTaskId(7, "task_vertex_refreshed")).thenReturn(Optional.of(task));
        when(remoteRequestResolver.isVertexTask(task)).thenReturn(true);
        when(taskFetchRefreshService.refreshWithResultForPolling(task))
                .thenReturn(TaskFetchRefreshResult.refreshed(task, responseBody, taskInfo));

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_vertex_refreshed");

        assertThat(payload.getContentType()).isEqualTo("video/mp4");
        assertThat(payload.getContent()).containsExactly(0, 1, 2, 3);
        verify(taskFetchRefreshService).refreshWithResultForPolling(task);
    }

    @Test
    void streamsCompletedTaskRemoteVideo() throws Exception {
        TaskEntity task = successTask();
        task.setPrivateData("{\"result_url\":\"https://video.example.com/result.mp4\"}");
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(taskRepository.findByTaskId(7, "task_remote")).thenReturn(Optional.of(task));
        TaskContentRemoteRequest remoteRequest = new TaskContentRemoteRequest(
                "https://video.example.com/result.mp4", java.util.Map.of());
        when(remoteRequestResolver.resolve(org.mockito.ArgumentMatchers.eq(task), org.mockito.ArgumentMatchers.any()))
                .thenReturn(remoteRequest);
        when(remoteContentClient.get("https://video.example.com/result.mp4", java.util.Map.of())).thenReturn(response);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getContentType()).thenReturn("video/mp4");
        when(response.getBody()).thenReturn(new ByteArrayInputStream(new byte[]{0, 1, 2}));

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_remote");
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (payload) {
            payload.writeTo(outputStream);
        }

        assertThat(outputStream.toByteArray()).containsExactly(0, 1, 2);
        verify(response).close();
    }

    @Test
    void streamsRemoteVideoThroughConfiguredChannelProxy() throws Exception {
        TaskEntity task = successTask();
        task.setPrivateData("{\"result_url\":\"https://video.example.com/result.mp4\"}");
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        TaskContentRemoteRequest remoteRequest = new TaskContentRemoteRequest(
                "https://video.example.com/result.mp4", java.util.Map.of(),
                "socks5h://proxy.example.com:1080");
        when(taskRepository.findByTaskId(7, "task_proxy")).thenReturn(Optional.of(task));
        when(remoteRequestResolver.resolve(org.mockito.ArgumentMatchers.eq(task), org.mockito.ArgumentMatchers.any()))
                .thenReturn(remoteRequest);
        when(remoteContentClient.get("https://video.example.com/result.mp4", java.util.Map.of(),
                "socks5h://proxy.example.com:1080")).thenReturn(response);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getContentType()).thenReturn("video/mp4");
        when(response.getBody()).thenReturn(new ByteArrayInputStream(new byte[]{0, 1, 2}));

        TaskContentPayload payload = taskContentProxyService.loadContent(7, "task_proxy");
        try (payload) {
            payload.writeTo(new ByteArrayOutputStream());
        }

        verify(remoteContentClient).get("https://video.example.com/result.mp4", java.util.Map.of(),
                "socks5h://proxy.example.com:1080");
        verify(response).close();
    }

    @Test
    void rejectsNonSuccessfulRemoteVideoResponse() throws Exception {
        TaskEntity task = successTask();
        task.setPrivateData("{\"result_url\":\"https://video.example.com/result.mp4\"}");
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(taskRepository.findByTaskId(7, "task_remote_error")).thenReturn(Optional.of(task));
        when(remoteRequestResolver.resolve(org.mockito.ArgumentMatchers.eq(task), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new TaskContentRemoteRequest("https://video.example.com/result.mp4", java.util.Map.of()));
        when(remoteContentClient.get("https://video.example.com/result.mp4", java.util.Map.of())).thenReturn(response);
        when(response.getStatusCode()).thenReturn(502);

        assertThatThrownBy(() -> taskContentProxyService.loadContent(7, "task_remote_error"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.BAD_GATEWAY));
        verify(response).close();
    }
}
