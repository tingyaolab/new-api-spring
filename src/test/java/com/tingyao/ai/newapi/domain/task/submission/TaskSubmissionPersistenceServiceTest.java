package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.submission.model.TaskSubmissionContext;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskSubmissionPersistenceServiceTest {

    @Test
    void persistsSeparatedPublicAndUpstreamIdsWithBillingSnapshot() throws Exception {
        TaskRepository taskRepository = mock(TaskRepository.class);
        when(taskRepository.insert(any(TaskEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TaskSubmissionPersistenceService service = service(taskRepository);

        TaskEntity persistedTask = service.persist(context(ChannelConstants.TYPE_GEMINI), result("task_public", "upstream-secret"));

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskRepository).insert(taskCaptor.capture());
        TaskEntity task = taskCaptor.getValue();
        Map<?, ?> properties = new ObjectMapper().readValue(task.getProperties(), Map.class);
        Map<?, ?> privateData = new ObjectMapper().readValue(task.getPrivateData(), Map.class);
        Map<?, ?> billingContext = (Map<?, ?>) privateData.get("billing_context");

        assertThat(persistedTask).isSameAs(task);
        assertThat(task.getTaskId()).isEqualTo("task_public");
        assertThat(task.getStatus()).isEqualTo("NOT_START");
        assertThat(task.getProgress()).isEqualTo("0%");
        assertThat(task.getData()).isEqualTo("{\"id\":\"upstream-secret\"}");
        assertThat(properties.get("origin_model_name")).isEqualTo("video-model");
        assertThat(privateData.get("upstream_task_id")).isEqualTo("upstream-secret");
        assertThat(privateData.get("key")).isEqualTo("channel-key");
        assertThat(privateData.get("node_name")).isEqualTo("task-node");
        assertThat(billingContext.get("model_price")).isEqualTo(0.5);
        assertThat(billingContext.get("per_call_billing")).isEqualTo(true);
    }

    @Test
    void generatesPublicIdAndDoesNotPersistKeyForOrdinaryChannel() throws Exception {
        TaskRepository taskRepository = mock(TaskRepository.class);
        when(taskRepository.insert(any(TaskEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TaskSubmissionPersistenceService service = service(taskRepository);

        service.persist(context(1), result(null, "upstream-id"));

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskRepository).insert(taskCaptor.capture());
        TaskEntity task = taskCaptor.getValue();
        Map<?, ?> privateData = new ObjectMapper().readValue(task.getPrivateData(), Map.class);
        assertThat(task.getTaskId()).matches("task_[A-Za-z0-9]{32}");
        assertThat(privateData.containsKey("key")).isFalse();
    }

    private TaskSubmissionPersistenceService service(TaskRepository taskRepository) {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setNodeName("task-node");
        return new TaskSubmissionPersistenceService(taskRepository, new ObjectMapper(), properties,
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    private TaskSubmissionContext context(int channelType) {
        TaskSubmissionContext context = new TaskSubmissionContext();
        context.setUserId(7);
        context.setTokenId(12);
        context.setGroup("default");
        context.setChannelId(88);
        context.setChannelType(channelType);
        context.setPlatform("video");
        context.setAction("generate");
        context.setOriginModelName("video-model");
        context.setUpstreamModelName("provider-video-model");
        context.setChannelKey("channel-key");
        context.setBillingSource("wallet");
        context.setOtherRatios(Map.of("completion_ratio", 1.5));
        context.setBillingSnapshot(new BillingSnapshot("video-model", "default", channelType, 0, 0,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                BigDecimal.ONE, false, false, true, new BigDecimal("0.5"), BigDecimal.ONE, 100));
        return context;
    }

    private TaskSubmitResult result(String publicTaskId, String upstreamTaskId) {
        TaskSubmitResult result = new TaskSubmitResult();
        result.setPublicTaskId(publicTaskId);
        result.setUpstreamTaskId(upstreamTaskId);
        result.setPlatform("video");
        result.setQuota(100);
        result.setTaskData(("{\"id\":\"" + upstreamTaskId + "\"}").getBytes(StandardCharsets.UTF_8));
        return result;
    }
}
