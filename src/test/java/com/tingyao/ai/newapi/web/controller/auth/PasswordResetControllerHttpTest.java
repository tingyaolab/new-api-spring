package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.auth.passwordreset.PasswordResetService;
import com.tingyao.ai.newapi.domain.auth.passwordreset.model.PasswordResetResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PasswordResetControllerHttpTest {

    private PasswordResetService passwordResetService;
    private I18nService i18nService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        passwordResetService = mock(PasswordResetService.class);
        i18nService = mock(I18nService.class);
        PasswordResetController controller = new PasswordResetController(
                passwordResetService,
                i18nService,
                new ObjectMapper()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void invalidEmailReturnsLocalizedGoCompatibleFailure() throws Exception {
        when(passwordResetService.sendResetEmail("invalid"))
                .thenReturn(PasswordResetResult.failure(I18nMessageKeys.COMMON_INVALID_PARAMS));
        when(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS)).thenReturn("无效的参数");

        mockMvc.perform(get("/api/reset_password").param("email", "invalid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("无效的参数"));
    }

    @Test
    void validResetReturnsGeneratedPassword() throws Exception {
        String token = "0123456789abcdef0123456789abcdef";
        when(passwordResetService.resetPassword("alice@example.com", token))
                .thenReturn(PasswordResetResult.success("a1b2c3d4e5f6"));

        mockMvc.perform(post("/api/user/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("a1b2c3d4e5f6"));
    }

    @Test
    void malformedJsonReturnsLocalizedFailureWithoutCallingService() throws Exception {
        when(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS)).thenReturn("Invalid parameters");

        mockMvc.perform(post("/api/user/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid parameters"));

        verify(passwordResetService, never()).resetPassword(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }
}
