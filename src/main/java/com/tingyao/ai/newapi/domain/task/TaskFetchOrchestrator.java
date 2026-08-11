package com.tingyao.ai.newapi.domain.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshResult;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.web.dto.task.TaskResponseView;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import com.tingyao.ai.newapi.web.dto.task.VideoGenerationFetchView;
import org.springframework.stereotype.Service;

@Service
public class TaskFetchOrchestrator {

    private final TaskRepository taskRepository;
    private final TaskAdapterRegistry taskAdapterRegistry;
    private final TaskResponseConverter taskResponseConverter;
    private final TaskFetchRefreshService taskFetchRefreshService;
    private final ObjectMapper objectMapper;

    public TaskFetchOrchestrator(TaskRepository taskRepository,
                                 TaskAdapterRegistry taskAdapterRegistry,
                                 TaskResponseConverter taskResponseConverter,
                                 TaskFetchRefreshService taskFetchRefreshService,
                                 ObjectMapper objectMapper) {
        this.taskRepository = taskRepository;
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.taskResponseConverter = taskResponseConverter;
        this.taskFetchRefreshService = taskFetchRefreshService;
        this.objectMapper = objectMapper;
    }

    public byte[] fetchOpenAiVideo(TokenContext tokenContext, String taskId) {
        TaskEntity task = loadUserTask(tokenContext, taskId);
        taskFetchRefreshService.refreshIfSupported(task);
        TaskAdapter taskAdapter = taskAdapterRegistry.require(task.getPlatform());
        return taskAdapter.convertToOpenAiVideo(task);
    }

    public TaskResponseView<?> fetchGenericVideo(TokenContext tokenContext, String taskId) {
        TaskEntity task = loadUserTask(tokenContext, taskId);
        TaskFetchRefreshResult refreshResult = taskFetchRefreshService.refreshWithResultIfSupported(task);
        TaskEntity refreshedTask = refreshResult.getTask();
        if (refreshResult.hasRealtimeResponse()) {
            return TaskResponseView.success(toVideoGenerationFetchView(refreshedTask, refreshResult.getResponseBody()));
        }
        TaskView taskView = taskResponseConverter.toTaskView(refreshedTask, true);
        return TaskResponseView.success(taskView);
    }

    private TaskEntity loadUserTask(TokenContext tokenContext, String taskId) {
        requireTokenContext(tokenContext);
        String normalizedTaskId = normalizeTaskId(taskId);
        ensurePersistenceAvailable();
        return taskRepository.findByTaskId(tokenContext.getUserId(), normalizedTaskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "task not found"));
    }

    private void ensurePersistenceAvailable() {
        if (!taskRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task persistence is not available");
        }
    }

    private String normalizeTaskId(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "task_id is required");
        }
        return taskId.trim();
    }

    private void requireTokenContext(TokenContext tokenContext) {
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
    }

    private VideoGenerationFetchView toVideoGenerationFetchView(TaskEntity task, byte[] responseBody) {
        VideoGenerationFetchView view = new VideoGenerationFetchView();
        view.setError(null);
        view.setFormat(detectVideoFormat(responseBody));
        view.setMetadata(null);
        view.setStatus(toSimpleStatus(task));
        view.setTaskId(task.getTaskId());
        view.setUrl(resolveResultUrl(task));
        return view;
    }

    private String detectVideoFormat(byte[] responseBody) {
        try {
            JsonNode firstVideo = objectMapper.readTree(responseBody).path("response").path("videos").path(0);
            String mimeType = firstVideo.path("mimeType").asText("").trim();
            if (mimeType.isBlank() || mimeType.contains("mp4")) {
                return "mp4";
            }
            return mimeType;
        } catch (Exception exception) {
            return "mp4";
        }
    }

    private String toSimpleStatus(TaskEntity task) {
        try {
            TaskStatus status = TaskStatus.valueOf(task.getStatus());
            return switch (status) {
                case SUCCESS -> "succeeded";
                case FAILURE -> "failed";
                case QUEUED, SUBMITTED -> "queued";
                default -> "processing";
            };
        } catch (Exception exception) {
            return "processing";
        }
    }

    private String resolveResultUrl(TaskEntity task) {
        TaskPrivateData privateData = readPrivateData(task);
        if (privateData.getResultUrl() != null && !privateData.getResultUrl().isBlank()) {
            return privateData.getResultUrl();
        }
        return task.getFailReason() == null ? "" : task.getFailReason();
    }

    private TaskPrivateData readPrivateData(TaskEntity task) {
        try {
            if (task.getPrivateData() == null || task.getPrivateData().isBlank()) {
                return new TaskPrivateData();
            }
            return objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
        } catch (Exception exception) {
            return new TaskPrivateData();
        }
    }
}
