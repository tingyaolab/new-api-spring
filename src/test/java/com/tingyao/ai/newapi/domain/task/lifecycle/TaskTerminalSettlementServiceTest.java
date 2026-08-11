package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.billing.TaskRefundService;
import com.tingyao.ai.newapi.domain.task.billing.TaskSuccessSettlementService;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class TaskTerminalSettlementServiceTest {

    @Test
    void skipsRefundForLegacyTimeoutFailure() {
        TaskRefundService taskRefundService = mock(TaskRefundService.class);
        TaskTerminalSettlementService service = new TaskTerminalSettlementService(
                taskRefundService, mock(TaskSuccessSettlementService.class));
        TaskEntity task = failureTask();
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setFailReason("legacy timeout");
        taskInfo.setSkipFailureRefund(true);

        service.settleAfterTerminalTransition(task, taskInfo);

        verify(taskRefundService, never()).refundOnFailure(task, "legacy timeout");
    }

    @Test
    void refundsOrdinaryFailure() {
        TaskRefundService taskRefundService = mock(TaskRefundService.class);
        TaskTerminalSettlementService service = new TaskTerminalSettlementService(
                taskRefundService, mock(TaskSuccessSettlementService.class));
        TaskEntity task = failureTask();
        TaskInfo taskInfo = new TaskInfo();
        taskInfo.setFailReason("upstream failed");

        service.settleAfterTerminalTransition(task, taskInfo);

        verify(taskRefundService).refundOnFailure(task, "upstream failed");
    }

    private TaskEntity failureTask() {
        TaskEntity task = new TaskEntity();
        task.setStatus(TaskStatus.FAILURE.name());
        return task;
    }
}
