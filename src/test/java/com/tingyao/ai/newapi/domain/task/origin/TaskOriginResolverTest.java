package com.tingyao.ai.newapi.domain.task.origin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证 remix 原任务必须在当前用户、原渠道和原计费快照内解析。 */
class TaskOriginResolverTest {

    private TaskRepository taskRepository;
    private ChannelRepository channelRepository;
    private TaskOriginResolver resolver;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        channelRepository = mock(ChannelRepository.class);
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        resolver = new TaskOriginResolver(taskRepository, channelRepository, new ObjectMapper());
    }

    @Test
    void resolvesPersistedModelAndBillingRatiosOnEnabledOriginChannel() {
        TaskEntity task = originTask();
        task.setProperties("{\"origin_model_name\":\"veo-model\"}");
        task.setPrivateData("{\"billing_context\":{\"other_ratios\":{\"seconds\":8.0,\"resolution\":1.5}}}");
        when(taskRepository.findByTaskId(7, "task_origin")).thenReturn(Optional.of(task));
        when(channelRepository.findById(9)).thenReturn(Optional.of(enabledChannel()));

        TaskOriginResolution resolution = resolver.resolve(tokenContext(), "task_origin");

        assertThat(resolution.getOriginModelName()).isEqualTo("veo-model");
        assertThat(resolution.getLockedChannel().getId()).isEqualTo(9);
        assertThat(resolution.getOtherRatios()).containsEntry("seconds", 8D).containsEntry("resolution", 1.5D);
    }

    @Test
    void fallsBackToLegacyTaskDataWhenBillingContextIsAbsent() {
        TaskEntity task = originTask();
        task.setData("{\"model\":\"legacy-model\",\"seconds\":\"5000\",\"size\":\"1792x1024\"}");
        when(taskRepository.findByTaskId(7, "task_origin")).thenReturn(Optional.of(task));
        when(channelRepository.findById(9)).thenReturn(Optional.of(enabledChannel()));

        TaskOriginResolution resolution = resolver.resolve(tokenContext(), "task_origin");

        assertThat(resolution.getOriginModelName()).isEqualTo("legacy-model");
        assertThat(resolution.getOtherRatios()).containsEntry("seconds", 3600D).containsEntry("size", 1.666667D);
    }

    @Test
    void rejectsOriginTaskOutsideCurrentUserOwnership() {
        when(taskRepository.findByTaskId(7, "task_other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve(tokenContext(), "task_other"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_ARGUMENT));
    }

    @Test
    void rejectsDisabledOriginChannel() {
        when(taskRepository.findByTaskId(7, "task_origin")).thenReturn(Optional.of(originTask()));
        ChannelEntity disabledChannel = enabledChannel();
        disabledChannel.setStatus(ChannelConstants.STATUS_AUTO_DISABLED);
        when(channelRepository.findById(9)).thenReturn(Optional.of(disabledChannel));

        assertThatThrownBy(() -> resolver.resolve(tokenContext(), "task_origin"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_ARGUMENT));
    }

    private TaskEntity originTask() {
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_origin");
        task.setUserId(7);
        task.setChannelId(9);
        return task;
    }

    private ChannelEntity enabledChannel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(9);
        channel.setStatus(ChannelConstants.STATUS_ENABLED);
        return channel;
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 7, "token", 0, 0, false, false, "", "default", "", false, null, -1L, false);
    }
}
