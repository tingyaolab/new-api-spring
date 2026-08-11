package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.content.TaskContentPayload;
import com.tingyao.ai.newapi.domain.task.content.TaskContentProxyService;
import com.tingyao.ai.newapi.web.filter.TaskContentAuthFilter;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证内容代理控制器的认证属性与二进制响应边界。 */
class TaskContentProxyControllerTest {

    @Test
    void returnsDecodedVideoPayloadForAuthenticatedUser() throws Exception {
        TaskContentProxyService taskContentProxyService = mock(TaskContentProxyService.class);
        byte[] content = "video".getBytes(StandardCharsets.UTF_8);
        when(taskContentProxyService.loadContent(7, "task_data"))
                .thenReturn(new TaskContentPayload(content, "video/mp4"));
        TaskContentProxyController controller = new TaskContentProxyController(taskContentProxyService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TaskContentAuthFilter.USER_ID_ATTRIBUTE, 7);

        ResponseEntity<StreamingResponseBody> response = controller.proxy("task_data", request);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        response.getBody().writeTo(outputStream);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("video/mp4");
        assertThat(response.getHeaders().getCacheControl()).contains("max-age=86400");
        assertThat(outputStream.toByteArray()).isEqualTo(content);
        verify(taskContentProxyService).loadContent(7, "task_data");
    }

    @Test
    void rejectsRequestWithoutContentAuthenticationAttribute() {
        TaskContentProxyController controller = new TaskContentProxyController(mock(TaskContentProxyService.class));

        assertThatThrownBy(() -> controller.proxy("task_data", new MockHttpServletRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }
}
