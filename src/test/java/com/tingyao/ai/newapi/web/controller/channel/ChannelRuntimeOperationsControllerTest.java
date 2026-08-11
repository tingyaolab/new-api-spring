package com.tingyao.ai.newapi.web.controller.channel;

import com.tingyao.ai.newapi.domain.channel.test.ChannelTestService;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateService;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskEnqueueResult;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelRuntimeOperationsControllerTest {

    @Test
    void activeChannelTestTaskReturnsLocalizedConflict() {
        Fixture fixture = fixture(false);
        when(fixture.i18nService.translate("channel.test_task_active"))
                .thenReturn("localized channel task conflict");

        ResponseEntity<Map<String, Object>> response = fixture.controller.testAllChannels();

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody()).containsEntry("success", false)
                .containsEntry("message", "localized channel task conflict");
        Map<?, ?> data = (Map<?, ?>) response.getBody().get("data");
        assertThat(data.get("task_id")).isEqualTo("task-1");
        assertThat(data.get("type")).isEqualTo("channel_test");
    }

    @Test
    void newModelUpdateTaskReturnsCreatedTaskIdentity() {
        Fixture fixture = fixture(true);

        ResponseEntity<Map<String, Object>> response = fixture.controller.detectAllUpstreamModelUpdates();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).containsEntry("success", true)
                .containsEntry("message", "");
        Map<?, ?> data = (Map<?, ?>) response.getBody().get("data");
        assertThat(data.get("task_id")).isEqualTo("task-1");
        assertThat(data.get("status")).isEqualTo("pending");
        assertThat(data.containsKey("type")).isFalse();
    }

    private Fixture fixture(boolean created) {
        SystemTaskService systemTaskService = mock(SystemTaskService.class);
        SystemTask task = mock(SystemTask.class);
        when(task.getTaskId()).thenReturn("task-1");
        when(task.getType()).thenReturn("channel_test");
        when(task.getStatus()).thenReturn("pending");
        when(systemTaskService.enqueueWithStatus(anyString(), any()))
                .thenReturn(new SystemTaskEnqueueResult(task, created));
        I18nService i18nService = mock(I18nService.class);
        ChannelRuntimeOperationsController controller = new ChannelRuntimeOperationsController(
                mock(ChannelTestService.class),
                systemTaskService,
                mock(ChannelRepository.class),
                mock(ChannelUpstreamModelUpdateService.class),
                i18nService);
        return new Fixture(controller, i18nService);
    }

    private static class Fixture {
        private final ChannelRuntimeOperationsController controller;
        private final I18nService i18nService;

        Fixture(ChannelRuntimeOperationsController controller, I18nService i18nService) {
            this.controller = controller;
            this.i18nService = i18nService;
        }
    }
}
