package com.tingyao.ai.newapi.web.advice;

import com.tingyao.ai.newapi.common.context.RequestContext;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerI18nTest {

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.clear();
    }

    @Test
    void translatesI18nBusinessExceptionWithoutChangingLegacyExceptionPath() {
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate("common.batch_too_many", Map.of("Max", 100)))
                .thenReturn("批量请求数量过多，最多 100 条");
        GlobalExceptionHandler handler = new GlobalExceptionHandler(i18nService);
        I18nBusinessException exception = new I18nBusinessException(
                ErrorCode.INVALID_ARGUMENT,
                "common.batch_too_many",
                Map.of("Max", 100)
        );
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/example");
        RequestContextHolder.set(new RequestContext("request-1", "POST", "/api/example"));

        ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleI18nBusiness(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getMessage()).isEqualTo("批量请求数量过多，最多 100 条");
        assertThat(response.getBody().getRequestId()).isEqualTo("request-1");
    }
}
