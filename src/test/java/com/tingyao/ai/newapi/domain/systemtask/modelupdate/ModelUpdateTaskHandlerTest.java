package com.tingyao.ai.newapi.domain.systemtask.modelupdate;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateResult;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateService;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification.ModelUpdateWatcherNotificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelUpdateTaskHandlerTest {

    @Test
    void runChecksEnabledChannelsAndFinishesWithSummary() throws Exception {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setModelUpdateEnabled(true);
        properties.getSystemTask().setModelUpdateIntervalMinutes(15);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelUpdateService updateService = mock(ChannelUpstreamModelUpdateService.class);
        SystemTaskService systemTaskService = mock(SystemTaskService.class);
        ModelUpdateWatcherNotificationService notificationService = mock(ModelUpdateWatcherNotificationService.class);
        ModelUpdateTaskHandler handler = new ModelUpdateTaskHandler(
                properties,
                channelRepository,
                updateService,
                systemTaskService,
                new SystemTaskJsonService(new com.fasterxml.jackson.databind.ObjectMapper()),
                notificationService,
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
        ChannelEntity enabled = channel(1, "enabled");
        ChannelEntity disabled = channel(2, "disabled");
        when(channelRepository.listEnabledChannels()).thenReturn(List.of(enabled, disabled));
        when(updateService.isCheckEnabled(enabled)).thenReturn(true);
        when(updateService.isCheckEnabled(disabled)).thenReturn(false);
        when(updateService.checkAndPersist(enabled, true, false)).thenReturn(
                new ChannelUpstreamModelUpdateResult(enabled, List.of("gpt-4.1"), List.of(), false, 0, false));

        handler.run(new SystemTaskExecutionContext(), task("{\"manual\":true}"), "runner-a");

        assertThat(handler.enabled()).isTrue();
        assertThat(handler.interval().toMinutes()).isEqualTo(15);
        ArgumentCaptor<Object> resultCaptor = ArgumentCaptor.forClass(Object.class);
        verify(systemTaskService).finishSucceeded(
                org.mockito.ArgumentMatchers.eq("systask_model_update"),
                org.mockito.ArgumentMatchers.eq("runner-a"),
                resultCaptor.capture());
        ChannelUpstreamModelUpdateSummary summary = (ChannelUpstreamModelUpdateSummary) resultCaptor.getValue();
        assertThat(summary.getCheckedChannels()).isEqualTo(1);
        assertThat(summary.getChangedChannels()).isEqualTo(1);
        assertThat(summary.getDetectedAddModels()).isEqualTo(1);
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(summary))
                .contains("\"checked_channels\":1")
                .contains("\"detected_add_models\":1");
        ArgumentCaptor<ModelUpdateNotificationReport> reportCaptor =
                ArgumentCaptor.forClass(ModelUpdateNotificationReport.class);
        verify(notificationService).notifyWatchers(
                org.mockito.ArgumentMatchers.eq(summary), reportCaptor.capture());
        assertThat(reportCaptor.getValue().getChannelSummaries()).hasSize(1);
        assertThat(reportCaptor.getValue().getAddModelSamples()).containsExactly("gpt-4.1");
    }

    private ChannelEntity channel(Integer id, String name) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setName(name);
        return channel;
    }

    private SystemTask task(String payload) {
        SystemTaskEntity entity = new SystemTaskEntity();
        entity.setId(1L);
        entity.setTaskId("systask_model_update");
        entity.setType(SystemTaskConstants.TYPE_MODEL_UPDATE);
        entity.setStatus(SystemTaskConstants.STATUS_RUNNING);
        entity.setActiveKey(SystemTaskConstants.TYPE_MODEL_UPDATE);
        entity.setPayload(payload);
        entity.setState("");
        entity.setResult("");
        entity.setError("");
        entity.setLockedBy("runner-a");
        entity.setCreatedAt(1000L);
        entity.setUpdatedAt(1000L);
        return new SystemTask(entity);
    }
}
