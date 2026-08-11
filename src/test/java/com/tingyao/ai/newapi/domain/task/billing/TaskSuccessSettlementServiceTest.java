package com.tingyao.ai.newapi.domain.task.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskSuccessSettlementServiceTest {

    @Test
    void settlesAdapterQuotaDeltaAndRecordsConsumption() {
        TaskAdapter adapter = new TaskAdapter() {
            @Override
            public String platform() {
                return "demo";
            }

            @Override
            public int adjustBillingOnComplete(TaskEntity task, TaskInfo taskInfo) {
                return 140;
            }
        };
        TaskFundingAdjustmentService fundingAdjustmentService = mock(TaskFundingAdjustmentService.class);
        TaskRepository taskRepository = mock(TaskRepository.class);
        UsageAccountingWriteService usageAccountingWriteService = mock(UsageAccountingWriteService.class);
        LogRepository logRepository = mock(LogRepository.class);
        when(taskRepository.updateQuota(1L, 140)).thenReturn(true);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        TaskSuccessSettlementService service = service(adapter, fundingAdjustmentService, taskRepository,
                usageAccountingWriteService, logRepository);
        TaskEntity task = task("{\"billing_source\":\"wallet\",\"token_id\":12,\"billing_context\":{\"origin_model_name\":\"demo-model\"}}");

        service.settleOnSuccess(task, successInfo());

        verify(fundingAdjustmentService).adjust(any(TaskEntity.class), any(), org.mockito.ArgumentMatchers.eq(40));
        verify(taskRepository).updateQuota(1L, 140);
        verify(usageAccountingWriteService).record(7, 88, 40);
        ArgumentCaptor<LogEntity> logCaptor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getType()).isEqualTo(2);
        assertThat(logCaptor.getValue().getQuota()).isEqualTo(40);
        assertThat(logCaptor.getValue().getOther()).contains("pre_consumed_quota").contains("actual_quota");
    }

    @Test
    void skipsSettlementForPerCallBilling() {
        TaskFundingAdjustmentService fundingAdjustmentService = mock(TaskFundingAdjustmentService.class);
        TaskRepository taskRepository = mock(TaskRepository.class);
        TaskSuccessSettlementService service = service(null, fundingAdjustmentService, taskRepository,
                mock(UsageAccountingWriteService.class), mock(LogRepository.class));
        TaskEntity task = task("{\"billing_context\":{\"origin_model_name\":\"demo-model\",\"per_call_billing\":true}}");

        service.settleOnSuccess(task, successInfo());

        verify(fundingAdjustmentService, never()).adjust(any(), any(), org.mockito.ArgumentMatchers.anyInt());
        verify(taskRepository, never()).updateQuota(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt());
    }

    private TaskSuccessSettlementService service(TaskAdapter adapter,
                                                 TaskFundingAdjustmentService fundingAdjustmentService,
                                                 TaskRepository taskRepository,
                                                 UsageAccountingWriteService usageAccountingWriteService,
                                                 LogRepository logRepository) {
        List<TaskAdapter> adapters = adapter == null ? List.of() : List.of(adapter);
        return new TaskSuccessSettlementService(
                new TaskAdapterRegistry(adapters),
                fundingAdjustmentService,
                mock(BillingRatioService.class),
                mock(BillingQuotaCalculator.class),
                taskRepository,
                usageAccountingWriteService,
                logRepository,
                new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    private TaskEntity task(String privateData) {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId("task_demo");
        task.setPlatform("demo");
        task.setUserId(7);
        task.setChannelId(88);
        task.setQuota(100);
        task.setGroup("default");
        task.setPrivateData(privateData);
        return task;
    }

    private TaskInfo successInfo() {
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setStatus(TaskStatus.SUCCESS);
        return taskInfo;
    }
}
