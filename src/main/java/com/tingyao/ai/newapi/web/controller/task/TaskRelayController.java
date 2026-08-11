package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.task.TaskFetchOrchestrator;
import com.tingyao.ai.newapi.domain.task.TaskRequestBodyLimitService;
import com.tingyao.ai.newapi.domain.task.TaskSubmitOrchestrator;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.support.web.BodyStorageService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.dto.task.TaskResponseView;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
public class TaskRelayController {

    private final BodyStorageService bodyStorageService;
    private final TaskRequestBodyLimitService taskRequestBodyLimitService;
    private final TaskSubmitOrchestrator taskSubmitOrchestrator;
    private final TaskFetchOrchestrator taskFetchOrchestrator;

    public TaskRelayController(BodyStorageService bodyStorageService,
                               TaskRequestBodyLimitService taskRequestBodyLimitService,
                               TaskSubmitOrchestrator taskSubmitOrchestrator,
                               TaskFetchOrchestrator taskFetchOrchestrator) {
        this.bodyStorageService = bodyStorageService;
        this.taskRequestBodyLimitService = taskRequestBodyLimitService;
        this.taskSubmitOrchestrator = taskSubmitOrchestrator;
        this.taskFetchOrchestrator = taskFetchOrchestrator;
    }

    @PostMapping("/v1/videos")
    public ResponseEntity<StreamingResponseBody> submitOpenAiVideo(HttpServletRequest request) {
        TaskSubmitRequest submitRequest = buildSubmitRequest(request, "openai_video", "generate", null);
        submitRequest.setOpenAiVideoApi(true);
        return submit(submitRequest);
    }

    @PostMapping("/v1/video/generations")
    public ResponseEntity<StreamingResponseBody> submitVideoGeneration(HttpServletRequest request) {
        TaskSubmitRequest submitRequest = buildSubmitRequest(request, "video_generation", "generate", null);
        return submit(submitRequest);
    }

    @PostMapping("/v1/videos/{video_id}/remix")
    public ResponseEntity<StreamingResponseBody> remixOpenAiVideo(@PathVariable("video_id") String videoId,
                                                                  HttpServletRequest request) {
        TaskSubmitRequest submitRequest = buildSubmitRequest(request, "openai_video_remix", "remixGenerate", videoId);
        submitRequest.setOpenAiVideoApi(true);
        return submit(submitRequest);
    }

    @GetMapping("/v1/videos/{task_id}")
    public ResponseEntity<StreamingResponseBody> fetchOpenAiVideo(@PathVariable("task_id") String taskId) {
        byte[] responseBody = taskFetchOrchestrator.fetchOpenAiVideo(requireTokenContext(), taskId);
        return stream(responseBody);
    }

    @GetMapping("/v1/video/generations/{task_id}")
    public TaskResponseView<?> fetchVideoGeneration(@PathVariable("task_id") String taskId) {
        return taskFetchOrchestrator.fetchGenericVideo(requireTokenContext(), taskId);
    }

    private ResponseEntity<StreamingResponseBody> submit(TaskSubmitRequest submitRequest) {
        TaskSubmitResult result = taskSubmitOrchestrator.submit(requireTokenContext(), submitRequest);
        byte[] responseBody = result.getClientResponseBody() == null ? result.getTaskData() : result.getClientResponseBody();
        return stream(responseBody);
    }

    private ResponseEntity<StreamingResponseBody> stream(byte[] responseBody) {
        return ResponseEntity.ok(outputStream -> {
            if (responseBody != null) {
                outputStream.write(responseBody);
            }
            outputStream.flush();
        });
    }

    private TaskSubmitRequest buildSubmitRequest(HttpServletRequest request,
                                                 String relayMode,
                                                 String action,
                                                 String originTaskId) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                taskRequestBodyLimitService.resolveMaxRequestBodyBytes()
        )) {
            TaskSubmitRequest submitRequest = new TaskSubmitRequest();
            submitRequest.setRequestPath(request.getRequestURI());
            submitRequest.setRelayMode(relayMode);
            submitRequest.setAction(action);
            submitRequest.setOriginTaskId(originTaskId);
            submitRequest.setBodyBytes(storedRequestBody.getBodyBytes());
            submitRequest.setHeaders(captureHeaders(request));
            return submitRequest;
        }
    }

    private Map<String, String> captureHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(name -> headers.put(name, request.getHeader(name)));
        return headers;
    }

    private TokenContext requireTokenContext() {
        return TokenContextHolder.get();
    }
}
