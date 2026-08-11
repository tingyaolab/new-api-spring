package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.origin.TaskOriginResolver;
import com.tingyao.ai.newapi.domain.task.submission.VeoTaskSubmissionService;
import org.springframework.stereotype.Service;

@Service
public class TaskSubmitOrchestrator {

    private final TaskAdapterRegistry taskAdapterRegistry;
    private final VeoTaskSubmissionService veoTaskSubmissionService;
    private final TaskOriginResolver taskOriginResolver;

    public TaskSubmitOrchestrator(TaskAdapterRegistry taskAdapterRegistry,
                                  VeoTaskSubmissionService veoTaskSubmissionService,
                                  TaskOriginResolver taskOriginResolver) {
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.veoTaskSubmissionService = veoTaskSubmissionService;
        this.taskOriginResolver = taskOriginResolver;
    }

    public TaskSubmitResult submit(TokenContext tokenContext, TaskSubmitRequest request) {
        requireTokenContext(tokenContext);
        TaskSubmitRequest normalizedRequest = normalizeRequest(request);
        if (normalizedRequest.getOriginTaskId() != null && !normalizedRequest.getOriginTaskId().isBlank()) {
            taskOriginResolver.resolve(tokenContext, normalizedRequest.getOriginTaskId());
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Task remix routing is not implemented");
        }
        if (normalizedRequest.getPlatform() == null || normalizedRequest.getPlatform().isBlank()) {
            return veoTaskSubmissionService.submit(tokenContext, normalizedRequest);
        }
        if (!taskAdapterRegistry.hasAdapters()) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Task submission is not implemented");
        }
        TaskAdapter taskAdapter = taskAdapterRegistry.require(normalizedRequest.getPlatform());
        taskAdapter.validateRequestAndSetAction(normalizedRequest);
        return taskAdapter.submit(normalizedRequest);
    }

    private TaskSubmitRequest normalizeRequest(TaskSubmitRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task submit request is required");
        }
        if (request.getAction() == null || request.getAction().isBlank()) {
            request.setAction("generate");
        }
        return request;
    }

    private void requireTokenContext(TokenContext tokenContext) {
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
    }
}
