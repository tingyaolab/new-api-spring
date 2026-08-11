package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.status.StatusTestService;
import com.tingyao.ai.newapi.support.status.model.StatusTestResult;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StatusTestControllerHttpTest {

    private StatusTestService statusTestService;
    private I18nService i18nService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        statusTestService = mock(StatusTestService.class);
        i18nService = mock(I18nService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new StatusTestController(statusTestService, i18nService)).build();
    }

    @Test
    void returnsGoCompatibleTopLevelSuccessResponse() throws Exception {
        when(statusTestService.testStatus()).thenReturn(new StatusTestResult(true, 3L));
        when(i18nService.translate(I18nMessageKeys.STATUS_SERVER_RUNNING))
                .thenReturn("Server is running");

        mockMvc.perform(get("/api/status/test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Server is running"))
                .andExpect(jsonPath("$.http_stats.active_connections").value(3L))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.requestId").doesNotExist());
    }

    @Test
    void returnsLocalizedServiceUnavailableWithoutHttpStats() throws Exception {
        when(statusTestService.testStatus()).thenReturn(new StatusTestResult(false, 0L));
        when(i18nService.translate(I18nMessageKeys.STATUS_DATABASE_CONNECTION_FAILED))
                .thenReturn("数据库连接失败");

        mockMvc.perform(get("/api/status/test"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("数据库连接失败"))
                .andExpect(jsonPath("$.http_stats").doesNotExist());
    }

    @Test
    void requiresAdminAuthentication() {
        assertThat(StatusTestController.class.isAnnotationPresent(AdminAuth.class)).isTrue();
    }
}
