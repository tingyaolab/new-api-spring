package com.tingyao.ai.newapi.web.controller.systemtask;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.dto.systemtask.SystemTaskView;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
@RootAuth
@RestController
@RequestMapping("/api/system-task")
public class SystemTaskController {

    private final SystemTaskService systemTaskService;
    private final SystemTaskJsonService jsonService;

    public SystemTaskController(SystemTaskService systemTaskService,
                                SystemTaskJsonService jsonService) {
        this.systemTaskService = systemTaskService;
        this.jsonService = jsonService;
    }

    @PostMapping("/log-cleanup")
    public ApiResponse<SystemTaskView> createLogCleanupTask(
            @RequestParam(name = "target_timestamp", required = false) Long targetTimestamp) {
        if (targetTimestamp == null || targetTimestamp <= 0L) {
            return ApiResponse.failure("target timestamp is required", null, RequestContextHolder.getRequestId());
        }
        SystemTask task = systemTaskService.startLogCleanupTask(targetTimestamp);
        return ApiResponse.success(toView(task), RequestContextHolder.getRequestId());
    }

    @GetMapping("/current")
    public ApiResponse<SystemTaskView> getCurrentTask(@RequestParam(name = "type", required = false) String type) {
        if (type == null || type.isBlank()) {
            return ApiResponse.failure("type is required", null, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(
                systemTaskService.findActiveByType(type).map(this::toView).orElse(null),
                RequestContextHolder.getRequestId());
    }

    @GetMapping("/list")
    public ApiResponse<List<SystemTaskView>> listTasks(@RequestParam(name = "limit", required = false) Integer limit) {
        int normalizedLimit = limit == null ? 20 : limit;
        List<SystemTaskView> taskViews = systemTaskService.listTasks(normalizedLimit).stream()
                .map(this::toView)
                .toList();
        return ApiResponse.success(taskViews, RequestContextHolder.getRequestId());
    }

    @GetMapping("/{task_id}")
    public ResponseEntity<ApiResponse<SystemTaskView>> getTask(@PathVariable("task_id") String taskId) {
        return systemTaskService.findByTaskId(taskId)
                .map(task -> ResponseEntity.ok(ApiResponse.success(toView(task), RequestContextHolder.getRequestId())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.failure("task not found", null, RequestContextHolder.getRequestId())));
    }

    private SystemTaskView toView(SystemTask task) {
        SystemTaskView view = new SystemTaskView();
        view.setId(task.getId());
        view.setTaskId(task.getTaskId());
        view.setType(task.getType());
        view.setStatus(task.getStatus());
        view.setActiveKey(task.getActiveKey());
        view.setPayload(jsonService.readJsonValue(task.getPayload()));
        view.setState(jsonService.readJsonValue(task.getState()));
        view.setResult(jsonService.readJsonValue(task.getResult()));
        view.setError(task.getError());
        view.setLockedBy(task.getLockedBy());
        view.setCreatedAt(task.getCreatedAt());
        view.setUpdatedAt(task.getUpdatedAt());
        return view;
    }
}
