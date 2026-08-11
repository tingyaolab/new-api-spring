package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.billing.TaskRefundService;
import com.tingyao.ai.newapi.domain.task.billing.TaskSuccessSettlementService;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import org.springframework.stereotype.Service;

@Service
public class TaskTerminalSettlementService {

    private final TaskRefundService taskRefundService;
    private final TaskSuccessSettlementService taskSuccessSettlementService;

    public TaskTerminalSettlementService(TaskRefundService taskRefundService,
                                         TaskSuccessSettlementService taskSuccessSettlementService) {
        this.taskRefundService = taskRefundService;
        this.taskSuccessSettlementService = taskSuccessSettlementService;
    }

    /** 终态资金操作只允许由获得 CAS 的状态推进者执行。 */
    public void settleAfterTerminalTransition(TaskEntity task, TaskInfo taskInfo) {
        if (TaskStatus.FAILURE.name().equals(task.getStatus())) {
            if (taskInfo.isSkipFailureRefund()) {
                return;
            }
            taskRefundService.refundOnFailure(task, taskInfo.getFailReason());
        } else if (TaskStatus.SUCCESS.name().equals(task.getStatus())) {
            taskSuccessSettlementService.settleOnSuccess(task, taskInfo);
        }
    }
}
