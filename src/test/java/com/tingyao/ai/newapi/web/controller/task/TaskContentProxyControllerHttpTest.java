package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.domain.task.content.TaskContentPayload;
import com.tingyao.ai.newapi.domain.task.content.TaskContentProxyService;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.TaskContentAuthenticationService;
import com.tingyao.ai.newapi.web.filter.TaskContentAuthFilter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证内容代理的 HTTP 路由、认证过滤器和二进制响应协作。 */
class TaskContentProxyControllerHttpTest {

    @Test
    void returnsVideoContentAfterContentAuthentication() throws Exception {
        TaskContentAuthenticationService authenticationService = mock(TaskContentAuthenticationService.class);
        when(authenticationService.authenticate(any())).thenReturn(7);
        TaskContentProxyService taskContentProxyService = mock(TaskContentProxyService.class);
        when(taskContentProxyService.loadContent(7, "task_data"))
                .thenReturn(new TaskContentPayload("video".getBytes(StandardCharsets.UTF_8), "video/mp4"));
        TaskContentAuthFilter authenticationFilter = new TaskContentAuthFilter(authenticationService,
                mock(OpenAiErrorResponseWriter.class));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TaskContentProxyController(taskContentProxyService))
                .addFilters(authenticationFilter).build();

        mockMvc.perform(get("/v1/videos/task_data/content"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(content().contentType("video/mp4"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=86400")))
                .andReturn();

        // 浏览器访问路径只通过内容认证过滤器进入代理服务。
        verify(taskContentProxyService).loadContent(7, "task_data");
    }
}
