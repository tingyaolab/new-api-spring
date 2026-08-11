package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContext;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskSubmissionUsageAccountingServiceTest {

    @Test
    void recordsInitialConsumptionLogAndUsageCounters() throws Exception {
        LogRepository logRepository = mock(LogRepository.class);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        UsageAccountingWriteService usageAccountingWriteService = mock(UsageAccountingWriteService.class);
        TaskSubmissionUsageAccountingService service = new TaskSubmissionUsageAccountingService(logRepository,
                usageAccountingWriteService, new ObjectMapper(), Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC));

        service.recordAcceptedSubmission(token(), request(), routeContext(), billingSnapshot(), submitResult());

        ArgumentCaptor<LogEntity> logCaptor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(logCaptor.capture());
        LogEntity logEntity = logCaptor.getValue();
        JsonNode other = new ObjectMapper().readTree(logEntity.getOther());
        assertThat(logEntity.getType()).isEqualTo(2);
        assertThat(logEntity.getQuota()).isEqualTo(120);
        assertThat(logEntity.getContent()).isEqualTo("操作 generate，按次计费");
        assertThat(other.path("is_task").asBoolean()).isTrue();
        assertThat(other.path("task_id").asText()).isEqualTo("task_public");
        assertThat(other.path("request_path").asText()).isEqualTo("/v1/videos");
        assertThat(other.path("is_model_mapped").asBoolean()).isTrue();
        verify(usageAccountingWriteService).record(7, 24, 120);
    }

    private TokenContext token() {
        return new TokenContext(12, 7, "task-token", 1000, 0, false, false, "", "default", false, null, 0L, false);
    }

    private TaskSubmitRequest request() {
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setAction("generate");
        request.setRequestPath("/v1/videos");
        return request;
    }

    private TaskRouteContext routeContext() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(24);
        return new TaskRouteContext("default", "veo-model", "upstream-veo", channel, "runtime-key");
    }

    private BillingSnapshot billingSnapshot() {
        return new BillingSnapshot("veo-model", "default", ChannelConstants.TYPE_GEMINI,
                0, 0, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE,
                false, false, true, new BigDecimal("0.001"), BigDecimal.ONE, 120);
    }

    private TaskSubmitResult submitResult() {
        TaskSubmitResult submitResult = new TaskSubmitResult();
        submitResult.setPublicTaskId("task_public");
        submitResult.setQuota(120);
        return submitResult;
    }
}
