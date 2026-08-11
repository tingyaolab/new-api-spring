package com.tingyao.ai.newapi.domain.systemtask.channeltest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.channel.disable.RootNotifier;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestOutcome;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestService;
import com.tingyao.ai.newapi.domain.systemtask.channeltest.ChannelTestPayload;
import com.tingyao.ai.newapi.domain.systemtask.channeltest.ChannelTestSummary;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChannelTestTaskHandlerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(2000L), ZoneOffset.UTC);

    private ChannelRepository channelRepository;
    private ChannelTestService channelTestService;
    private ChannelDisableTrigger channelDisableTrigger;
    private RootNotifier rootNotifier;
    private SystemTaskService systemTaskService;
    private SystemTaskJsonService jsonService;
    private ChannelTestTaskHandler handler;

    @BeforeEach
    void setUp() {
        NewApiProperties properties = new NewApiProperties();
        channelRepository = mock(ChannelRepository.class);
        channelTestService = mock(ChannelTestService.class);
        channelDisableTrigger = mock(ChannelDisableTrigger.class);
        rootNotifier = mock(RootNotifier.class);
        systemTaskService = mock(SystemTaskService.class);
        jsonService = new SystemTaskJsonService(new ObjectMapper());
        handler = new ChannelTestTaskHandler(
                properties,
                channelRepository,
                channelTestService,
                channelDisableTrigger,
                rootNotifier,
                systemTaskService,
                jsonService,
                CLOCK);
    }

    @Test
    void runTestsChannelsAndFinishesWithSummary() {
        ChannelEntity enabledChannel = channel(1, ChannelConstants.STATUS_ENABLED);
        ChannelEntity autoDisabledChannel = channel(2, ChannelConstants.STATUS_AUTO_DISABLED);
        when(channelRepository.listSystemTestChannels()).thenReturn(List.of(enabledChannel, autoDisabledChannel));
        when(channelTestService.testChannel(1, null)).thenReturn(ChannelTestOutcome.success(120L));
        when(channelTestService.testChannel(2, null)).thenReturn(ChannelTestOutcome.failure("bad", 80L, "upstream_error"));

        handler.run(new SystemTaskExecutionContext(), task(), "runner-a");

        ArgumentCaptor<Object> resultCaptor = ArgumentCaptor.forClass(Object.class);
        verify(systemTaskService).finishSucceeded(eq("systask_channel_test"), eq("runner-a"), resultCaptor.capture());
        ChannelTestSummary summary = (ChannelTestSummary) resultCaptor.getValue();
        assertThat(summary.getTested()).isEqualTo(2);
        assertThat(summary.getSucceeded()).isEqualTo(1);
        assertThat(summary.getFailed()).isEqualTo(1);
        assertThat(summary.getEnabled()).isZero();
        verify(channelRepository).updateResponseTime(1, 120L, 2000L);
        verify(channelRepository).updateResponseTime(2, 80L, 2000L);
        verify(systemTaskService, atLeastOnce()).updateState(eq("systask_channel_test"), eq("runner-a"), any());
    }

    @Test
    void enabledUsesSystemTaskConfig() {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setChannelTestEnabled(true);
        ChannelTestTaskHandler configuredHandler = new ChannelTestTaskHandler(
                properties,
                channelRepository,
                channelTestService,
                channelDisableTrigger,
                rootNotifier,
                systemTaskService,
                jsonService,
                CLOCK);

        assertThat(configuredHandler.enabled()).isTrue();
        assertThat(configuredHandler.interval().toMinutes()).isEqualTo(10);
    }

    @Test
    void runTriggersAutoDisableWhenEnabledChannelFailsInBatchTest() {
        ChannelEntity enabledChannel = channel(1, ChannelConstants.STATUS_ENABLED);
        enabledChannel.setAutoBan(1);
        when(channelRepository.listSystemTestChannels()).thenReturn(List.of(enabledChannel));
        when(channelTestService.testChannel(1, null)).thenReturn(ChannelTestOutcome.upstreamFailure(
                "Upstream returned status code 401",
                50L,
                "upstream_status_401",
                401,
                "{\"error\":{\"message\":\"invalid key\"}}",
                "sk-test"
        ));

        handler.run(new SystemTaskExecutionContext(), task(), "runner-a");

        ArgumentCaptor<Object> resultCaptor = ArgumentCaptor.forClass(Object.class);
        verify(systemTaskService).finishSucceeded(eq("systask_channel_test"), eq("runner-a"), resultCaptor.capture());
        ChannelTestSummary summary = (ChannelTestSummary) resultCaptor.getValue();
        assertThat(summary.getFailed()).isEqualTo(1);
        assertThat(summary.getDisabled()).isEqualTo(1);
        verify(channelDisableTrigger).triggerAsyncOnUpstreamStatus(
                eq(enabledChannel),
                eq(false),
                eq("sk-test"),
                eq(401),
                eq("{\"error\":{\"message\":\"invalid key\"}}")
        );
    }

    @Test
    void runNotifiesRootAfterManualChannelTestCompletes() {
        when(channelRepository.listSystemTestChannels()).thenReturn(List.of());

        handler.run(new SystemTaskExecutionContext(), task(), "runner-a");

        verify(rootNotifier).notifyRoot(
                SystemTaskConstants.TYPE_CHANNEL_TEST,
                "通道测试完成",
                "所有通道测试已完成"
        );
    }

    @Test
    void scheduledRunDoesNotNotifyRoot() {
        when(channelRepository.listSystemTestChannels()).thenReturn(List.of());

        handler.run(new SystemTaskExecutionContext(), task(false), "runner-a");

        verifyNoInteractions(rootNotifier);
    }

    @Test
    void rootNotificationFailureDoesNotFailChannelTestTask() {
        when(channelRepository.listSystemTestChannels()).thenReturn(List.of());
        doThrow(new IllegalStateException("notification unavailable"))
                .when(rootNotifier)
                .notifyRoot(
                        SystemTaskConstants.TYPE_CHANNEL_TEST,
                        "通道测试完成",
                        "所有通道测试已完成"
                );

        handler.run(new SystemTaskExecutionContext(), task(), "runner-a");

        verify(systemTaskService).finishSucceeded(eq("systask_channel_test"), eq("runner-a"), any());
    }

    private SystemTask task() {
        return task(true);
    }

    private SystemTask task(boolean notify) {
        SystemTaskEntity entity = new SystemTaskEntity();
        entity.setId(1L);
        entity.setTaskId("systask_channel_test");
        entity.setType(SystemTaskConstants.TYPE_CHANNEL_TEST);
        entity.setStatus(SystemTaskConstants.STATUS_RUNNING);
        entity.setActiveKey(SystemTaskConstants.TYPE_CHANNEL_TEST);
        entity.setPayload(jsonService.writeJson(new ChannelTestPayload("scheduled_all", notify)));
        entity.setState("");
        entity.setResult("");
        entity.setError("");
        entity.setLockedBy("runner-a");
        entity.setCreatedAt(1000L);
        entity.setUpdatedAt(1000L);
        return new SystemTask(entity);
    }

    private ChannelEntity channel(Integer id, Integer status) {
        ChannelEntity entity = new ChannelEntity();
        entity.setId(id);
        entity.setStatus(status);
        entity.setName("channel-" + id);
        entity.setAutoBan(1);
        return entity;
    }
}
