package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.content.TaskContentProxyService;
import com.tingyao.ai.newapi.domain.task.content.TaskContentPayload;
import com.tingyao.ai.newapi.web.filter.TaskContentAuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import java.util.concurrent.TimeUnit;

@RestController
public class TaskContentProxyController {

    private final TaskContentProxyService taskContentProxyService;

    public TaskContentProxyController(TaskContentProxyService taskContentProxyService) {
        this.taskContentProxyService = taskContentProxyService;
    }

    @GetMapping("/v1/videos/{task_id}/content")
    public ResponseEntity<StreamingResponseBody> proxy(@PathVariable("task_id") String taskId, HttpServletRequest request) {
        TaskContentPayload payload = taskContentProxyService.loadContent(requireUserId(request), taskId);
        StreamingResponseBody responseBody = outputStream -> {
            try (payload) {
                payload.writeTo(outputStream);
            }
        };
        return ResponseEntity.ok().contentType(org.springframework.http.MediaType.parseMediaType(payload.getContentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic()).body(responseBody);
    }

    private Integer requireUserId(HttpServletRequest request) {
        Object userId = request.getAttribute(TaskContentAuthFilter.USER_ID_ATTRIBUTE);
        if (userId instanceof Number number) {
            return number.intValue();
        }
        throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
    }
}
