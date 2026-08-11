package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.util.List;
import java.util.Map;

public interface TaskAdapter {

    String platform();

    default void validateRequestAndSetAction(TaskSubmitRequest request) {
    }

    default Map<String, Double> estimateBilling(TaskSubmitRequest request) {
        return Map.of();
    }

    default TaskSubmitResult submit(TaskSubmitRequest request) {
        throw notImplemented("Task submit is not implemented for platform: " + platform());
    }

    default TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
        return submit(request);
    }

    default Map<String, Double> adjustBillingOnSubmit(TaskSubmitRequest request, byte[] taskData) {
        return Map.of();
    }

    default int adjustBillingOnComplete(TaskEntity task, TaskInfo taskInfo) {
        return 0;
    }

    default byte[] fetchTask(TaskFetchRequest request) {
        throw notImplemented("Task fetch is not implemented for platform: " + platform());
    }

    default TaskInfo parseTaskResult(byte[] responseBody) {
        throw notImplemented("Task result parsing is not implemented for platform: " + platform());
    }

    default byte[] convertToOpenAiVideo(TaskEntity task) {
        throw notImplemented("OpenAI video conversion is not implemented for platform: " + platform());
    }

    default List<String> modelNames() {
        return List.of();
    }

    default String channelName() {
        return platform();
    }

    private BusinessException notImplemented(String message) {
        return new BusinessException(ErrorCode.NOT_IMPLEMENTED, message);
    }
}
