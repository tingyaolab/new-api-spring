package com.tingyao.ai.newapi.domain.task.refresh;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskStatusAdvanceService;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskFetchRefreshServiceTest {

    @Test
    void refreshesGeminiTaskWithChannelCredentialsAndCasService() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("24");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.IN_PROGRESS);
        adapter.setTaskInfo(taskInfo);
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository,
                channelKeyCodec,
                new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService,
                new ObjectMapper());
        TaskEntity task = taskEntity();
        ChannelEntity channel = channel(ChannelConstants.TYPE_GEMINI, "");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("channel-key");

        TaskEntity refreshedTask = service.refreshIfSupported(task);

        assertThat(refreshedTask).isSameAs(task);
        assertThat(adapter.getRequest().getBaseUrl()).isEqualTo("https://generativelanguage.googleapis.com");
        assertThat(adapter.getRequest().getKey()).isEqualTo("channel-key");
        assertThat(adapter.getRequest().getBody())
                .containsEntry("task_id", "upstream_task")
                .containsEntry("action", "generate");
        verify(taskStatusAdvanceService).advance(task, taskInfo);
    }

    @Test
    void skipsNonRealtimeChannelWithoutCallingUpstream() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("99");
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository,
                channelKeyCodec,
                new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService,
                new ObjectMapper());
        ChannelEntity channel = channel(99, "https://example.com");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));

        service.refreshIfSupported(taskEntity());

        assertThat(adapter.getRequest()).isNull();
        verify(channelKeyCodec, never()).decode(channel);
        verify(taskStatusAdvanceService, never()).advance(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void fallsBackToPersistedTaskWhenUpstreamRefreshFails() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("41");
        adapter.setFailOnFetch(true);
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository,
                channelKeyCodec,
                new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService,
                new ObjectMapper());
        ChannelEntity channel = channel(ChannelConstants.TYPE_VERTEX_AI, "https://vertex.example.com");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("channel-key");
        TaskEntity task = taskEntity();

        assertThat(service.refreshIfSupported(task)).isSameAs(task);

        assertThat(adapter.getRequest().getBaseUrl()).isEqualTo("https://vertex.example.com");
        verify(taskStatusAdvanceService, never()).advance(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void pollingRefreshPrefersSubmittedTaskKeyOverCurrentChannelKey() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("41");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.IN_PROGRESS);
        adapter.setTaskInfo(taskInfo);
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository, channelKeyCodec, new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService, new ObjectMapper());
        ChannelEntity channel = channel(ChannelConstants.TYPE_VERTEX_AI, "https://vertex.example.com");
        TaskEntity task = taskEntity();
        task.setPrivateData("{\"upstream_task_id\":\"upstream_task\",\"key\":\"submitted-key\"}");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("rotated-channel-key");

        service.refreshForPolling(task);

        assertThat(adapter.getRequest().getKey()).isEqualTo("submitted-key");
        verify(channelKeyCodec, never()).decode(channel);
    }

    @Test
    void realtimeRefreshUsesCurrentChannelKeyWhenTaskHasStoredKey() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("41");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.IN_PROGRESS);
        adapter.setTaskInfo(taskInfo);
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository, channelKeyCodec, new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService, new ObjectMapper());
        ChannelEntity channel = channel(ChannelConstants.TYPE_VERTEX_AI, "https://vertex.example.com");
        TaskEntity task = taskEntity();
        task.setPrivateData("{\"upstream_task_id\":\"upstream_task\",\"key\":\"submitted-key\"}");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("current-channel-key");

        service.refreshIfSupported(task);

        assertThat(adapter.getRequest().getKey()).isEqualTo("current-channel-key");
        verify(taskStatusAdvanceService).advance(task, taskInfo);
    }

    @Test
    void returnsRealtimeResponseBodyWhenRefreshSucceeds() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        TaskStatusAdvanceService taskStatusAdvanceService = mock(TaskStatusAdvanceService.class);
        RecordingTaskAdapter adapter = new RecordingTaskAdapter("24");
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        adapter.setTaskInfo(taskInfo);
        adapter.setResponseBody("{\"done\":true}".getBytes(StandardCharsets.UTF_8));
        TaskFetchRefreshService service = new TaskFetchRefreshService(
                channelRepository, channelKeyCodec, new TaskAdapterRegistry(List.of(adapter)),
                taskStatusAdvanceService, new ObjectMapper());
        ChannelEntity channel = channel(ChannelConstants.TYPE_GEMINI, "");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(88)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("channel-key");
        TaskEntity task = taskEntity();

        TaskFetchRefreshResult result = service.refreshWithResultIfSupported(task);

        assertThat(result.getTask()).isSameAs(task);
        assertThat(result.hasRealtimeResponse()).isTrue();
        assertThat(result.getTaskInfo()).isSameAs(taskInfo);
        assertThat(new String(result.getResponseBody(), StandardCharsets.UTF_8)).isEqualTo("{\"done\":true}");
    }

    private ChannelEntity channel(int type, String baseUrl) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(88);
        channel.setType(type);
        channel.setBaseUrl(baseUrl);
        return channel;
    }

    private TaskEntity taskEntity() {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId("task_demo");
        task.setChannelId(88);
        task.setAction("generate");
        task.setPrivateData("{\"upstream_task_id\":\"upstream_task\"}");
        return task;
    }

    private static class RecordingTaskAdapter implements TaskAdapter {

        private final String platform;
        private TaskFetchRequest request;
        private TaskInfo taskInfo;
        private byte[] responseBody = new byte[0];
        private boolean failOnFetch;

        private RecordingTaskAdapter(String platform) {
            this.platform = platform;
        }

        @Override
        public String platform() {
            return platform;
        }

        @Override
        public byte[] fetchTask(TaskFetchRequest request) {
            this.request = request;
            if (failOnFetch) {
                throw new IllegalStateException("upstream unavailable");
            }
            return responseBody;
        }

        @Override
        public TaskInfo parseTaskResult(byte[] responseBody) {
            return taskInfo;
        }

        private TaskFetchRequest getRequest() {
            return request;
        }

        private void setTaskInfo(TaskInfo taskInfo) {
            this.taskInfo = taskInfo;
        }

        private void setResponseBody(byte[] responseBody) {
            this.responseBody = responseBody;
        }

        private void setFailOnFetch(boolean failOnFetch) {
            this.failOnFetch = failOnFetch;
        }
    }
}
