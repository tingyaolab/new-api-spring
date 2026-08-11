package com.tingyao.ai.newapi.web.controller.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.task.TaskFetchOrchestrator;
import com.tingyao.ai.newapi.domain.task.TaskRequestBodyLimitService;
import com.tingyao.ai.newapi.domain.task.TaskSubmitOrchestrator;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.web.dto.task.TaskResponseView;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.web.advice.OpenAiCompatibleExceptionHandler;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证视频提交接口的 HTTP 入口与认证上下文边界。 */
class TaskRelayControllerHttpTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void postsOpenAiVideoRequestWithAuthenticatedTokenContext() throws Exception {
        TaskSubmitOrchestrator taskSubmitOrchestrator = mock(TaskSubmitOrchestrator.class);
        TaskRequestBodyLimitService requestBodyLimitService = mock(TaskRequestBodyLimitService.class);
        when(requestBodyLimitService.resolveMaxRequestBodyBytes()).thenReturn(1024L);
        // 编排服务只返回已经隔离上游 ID 的公开响应。
        TaskSubmitResult submitResult = new TaskSubmitResult();
        submitResult.setClientResponseBody("{\"id\":\"task_public\",\"status\":\"queued\"}"
                .getBytes(StandardCharsets.UTF_8));
        when(taskSubmitOrchestrator.submit(any(), any())).thenReturn(submitResult);
        MockMvc mockMvc = mockMvc(taskSubmitOrchestrator, requestBodyLimitService, mock(TaskFetchOrchestrator.class));

        // 使用真实 HTTP 请求体，验证 BodyStorageService 的入口行为。
        mockMvc.perform(post("/v1/videos")
                        .contentType("application/json")
                        .content("{\"model\":\"veo-model\",\"prompt\":\"A lake\"}"))
                .andExpect(status().isOk());

        // HTTP 控制器只负责构造请求，模型选路仍由任务编排服务完成。
        ArgumentCaptor<TaskSubmitRequest> requestCaptor = ArgumentCaptor.forClass(TaskSubmitRequest.class);
        ArgumentCaptor<TokenContext> tokenCaptor = ArgumentCaptor.forClass(TokenContext.class);
        verify(taskSubmitOrchestrator).submit(tokenCaptor.capture(), requestCaptor.capture());
        // 认证过滤器创建的上下文必须原样传给任务编排。
        assertThat(tokenCaptor.getValue().getTokenId()).isEqualTo(12);
        assertThat(requestCaptor.getValue().getRequestPath()).isEqualTo("/v1/videos");
        assertThat(requestCaptor.getValue().getRelayMode()).isEqualTo("openai_video");
        assertThat(requestCaptor.getValue().getAction()).isEqualTo("generate");
        assertThat(requestCaptor.getValue().isOpenAiVideoApi()).isTrue();
        assertThat(new String(requestCaptor.getValue().getBodyBytes(), StandardCharsets.UTF_8))
                .contains("veo-model");
    }

    @Test
    void postsGenericVideoGenerationWithGenericRelayMode() throws Exception {
        TaskSubmitOrchestrator taskSubmitOrchestrator = mock(TaskSubmitOrchestrator.class);
        TaskRequestBodyLimitService requestBodyLimitService = mock(TaskRequestBodyLimitService.class);
        when(requestBodyLimitService.resolveMaxRequestBodyBytes()).thenReturn(1024L);
        when(taskSubmitOrchestrator.submit(any(), any())).thenReturn(response("task_generic"));

        mockMvc(taskSubmitOrchestrator, requestBodyLimitService, mock(TaskFetchOrchestrator.class))
                .perform(post("/v1/video/generations").contentType("application/json")
                        .content("{\"model\":\"veo-model\",\"prompt\":\"A lake\"}"))
                .andExpect(status().isOk());

        // 通用路径不声明 OpenAI Video API 响应约束。
        TaskSubmitRequest submitRequest = capturedRequest(taskSubmitOrchestrator);
        assertThat(submitRequest.getRequestPath()).isEqualTo("/v1/video/generations");
        assertThat(submitRequest.getRelayMode()).isEqualTo("video_generation");
        assertThat(submitRequest.getAction()).isEqualTo("generate");
        assertThat(submitRequest.isOpenAiVideoApi()).isFalse();
    }

    @Test
    void postsOpenAiVideoRemixWithOriginTaskId() throws Exception {
        TaskSubmitOrchestrator taskSubmitOrchestrator = mock(TaskSubmitOrchestrator.class);
        TaskRequestBodyLimitService requestBodyLimitService = mock(TaskRequestBodyLimitService.class);
        when(requestBodyLimitService.resolveMaxRequestBodyBytes()).thenReturn(1024L);
        when(taskSubmitOrchestrator.submit(any(), any())).thenReturn(response("task_remix"));

        mockMvc(taskSubmitOrchestrator, requestBodyLimitService, mock(TaskFetchOrchestrator.class))
                .perform(post("/v1/videos/task_origin/remix").contentType("application/json")
                        .content("{\"model\":\"veo-model\",\"prompt\":\"A lake\"}"))
                .andExpect(status().isOk());

        // remix 必须携带公开原任务 ID，供后续渠道锁定逻辑使用。
        TaskSubmitRequest submitRequest = capturedRequest(taskSubmitOrchestrator);
        assertThat(submitRequest.getRelayMode()).isEqualTo("openai_video_remix");
        assertThat(submitRequest.getAction()).isEqualTo("remixGenerate");
        assertThat(submitRequest.getOriginTaskId()).isEqualTo("task_origin");
        assertThat(submitRequest.isOpenAiVideoApi()).isTrue();
    }

    @Test
    void fetchesOpenAiVideoByPublicTaskId() throws Exception {
        TaskFetchOrchestrator taskFetchOrchestrator = mock(TaskFetchOrchestrator.class);
        when(taskFetchOrchestrator.fetchOpenAiVideo(any(), org.mockito.ArgumentMatchers.eq("task_public")))
                .thenReturn("{\"id\":\"task_public\",\"status\":\"queued\"}".getBytes(StandardCharsets.UTF_8));

        mockMvc(mock(TaskSubmitOrchestrator.class), mock(TaskRequestBodyLimitService.class), taskFetchOrchestrator)
                .perform(get("/v1/videos/task_public"))
                .andExpect(status().isOk());

        verify(taskFetchOrchestrator).fetchOpenAiVideo(any(), org.mockito.ArgumentMatchers.eq("task_public"));
    }

    @Test
    void fetchesGenericVideoWithTaskResponseWrapper() throws Exception {
        TaskFetchOrchestrator taskFetchOrchestrator = mock(TaskFetchOrchestrator.class);
        TaskView taskView = new TaskView();
        taskView.setTaskId("task_generic");
        taskView.setStatus("QUEUED");
        doReturn(TaskResponseView.success(taskView))
                .when(taskFetchOrchestrator).fetchGenericVideo(any(), org.mockito.ArgumentMatchers.eq("task_generic"));

        mockMvc(mock(TaskSubmitOrchestrator.class), mock(TaskRequestBodyLimitService.class), taskFetchOrchestrator)
                .perform(get("/v1/video/generations/task_generic"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"code\":\"success\",\"data\":{\"task_id\":\"task_generic\",\"status\":\"QUEUED\"}}"));

        verify(taskFetchOrchestrator).fetchGenericVideo(any(), org.mockito.ArgumentMatchers.eq("task_generic"));
    }

    @Test
    void rejectsOversizedVideoRequestWithPayloadTooLargeResponse() throws Exception {
        TaskRequestBodyLimitService requestBodyLimitService = mock(TaskRequestBodyLimitService.class);
        when(requestBodyLimitService.resolveMaxRequestBodyBytes()).thenReturn(1L);
        TaskSubmitOrchestrator taskSubmitOrchestrator = mock(TaskSubmitOrchestrator.class);

        mockMvc(taskSubmitOrchestrator, requestBodyLimitService, mock(TaskFetchOrchestrator.class))
                .perform(post("/v1/videos").contentType("application/json").content("{}"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(content().json("{\"error\":{\"message\":\"Request body is too large\",\"type\":\"new_api_error\"}}"));

        // 读取阶段已拒绝超限请求，不能触发任务编排。
        verify(taskSubmitOrchestrator, never()).submit(any(), any());
    }

    private TaskSubmitResult response(String taskId) {
        TaskSubmitResult submitResult = new TaskSubmitResult();
        submitResult.setClientResponseBody(("{\"id\":\"" + taskId + "\",\"status\":\"queued\"}")
                .getBytes(StandardCharsets.UTF_8));
        return submitResult;
    }

    private TaskSubmitRequest capturedRequest(TaskSubmitOrchestrator taskSubmitOrchestrator) {
        ArgumentCaptor<TaskSubmitRequest> requestCaptor = ArgumentCaptor.forClass(TaskSubmitRequest.class);
        verify(taskSubmitOrchestrator).submit(any(), requestCaptor.capture());
        return requestCaptor.getValue();
    }

    private MockMvc mockMvc(TaskSubmitOrchestrator taskSubmitOrchestrator,
                            TaskRequestBodyLimitService requestBodyLimitService,
                            TaskFetchOrchestrator taskFetchOrchestrator) throws Exception {
        // 保留实际控制器和请求体服务，仅替换外部编排依赖。
        TaskRelayController controller = new TaskRelayController(com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(), requestBodyLimitService,
                taskSubmitOrchestrator, taskFetchOrchestrator);
        // 模拟 TokenAuthFilter 成功后写入 ThreadLocal 的行为。
        OncePerRequestFilter tokenContextFilter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain filterChain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                TokenContextHolder.set(token());
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    TokenContextHolder.clear();
                }
            }
        };
        tokenContextFilter.init(new MockFilterConfig());
        // standaloneSetup 仍执行 Spring MVC 的路径匹配与响应写出。
        OpenAiCompatibleExceptionHandler exceptionHandler = new OpenAiCompatibleExceptionHandler(
                new OpenAiErrorResponseWriter(new ObjectMapper()),
                new ClaudeErrorResponseWriter(new ObjectMapper()));
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(exceptionHandler)
                .addFilters(tokenContextFilter).build();
    }

    private TokenContext token() {
        return new TokenContext(12, 7, "task-token", 1000, 0, false, false, "", "default", false, null, 0L, false);
    }
}
