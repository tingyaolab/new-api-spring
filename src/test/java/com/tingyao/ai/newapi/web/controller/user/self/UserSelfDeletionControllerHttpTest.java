package com.tingyao.ai.newapi.web.controller.user.self;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.user.self.UserSelfDeletionService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserSelfDeletionControllerHttpTest {

    private UserSelfDeletionService userSelfDeletionService;
    private I18nService i18nService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        userSelfDeletionService = mock(UserSelfDeletionService.class);
        i18nService = mock(I18nService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new UserSelfDeletionController(userSelfDeletionService))
                .setControllerAdvice(new GlobalExceptionHandler(i18nService))
                .build();
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void deletesOnlyAuthenticatedUserAndIgnoresRequestBody() throws Exception {
        mockMvc.perform(delete("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":100,\"password\":\"ignored\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""));

        verify(userSelfDeletionService).delete(7);
    }

    @Test
    void rejectsMissingAuthenticationWithLocalizedError() throws Exception {
        AuthContextHolder.clear();
        when(i18nService.translate(eq(I18nMessageKeys.AUTH_NOT_LOGGED_IN), anyMap()))
                .thenReturn("未登录");

        mockMvc.perform(delete("/api/user/self"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("未登录"));
    }
}
