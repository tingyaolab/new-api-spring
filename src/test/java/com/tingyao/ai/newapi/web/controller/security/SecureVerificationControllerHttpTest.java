package com.tingyao.ai.newapi.web.controller.security;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationResult;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationService;
import com.tingyao.ai.newapi.web.dto.security.SecureVerificationView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecureVerificationControllerHttpTest {

    @AfterEach
    void clearAuthContext() {
        AuthContextHolder.clear();
    }

    @Test
    void shouldReturnGoCompatibleFailurePayloadForRejectedVerification() throws Exception {
        SecureVerificationService service = mock(SecureVerificationService.class);
        when(service.verify(eq(7), any(), any())).thenReturn(SecureVerificationResult.failure("验证失败，请检查验证码"));
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));

        mockMvc(service).perform(post("/api/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"2fa\",\"code\":\"000000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("验证失败，请检查验证码"));
    }

    @Test
    void shouldReturnVerificationExpiryWhenSuccessful() throws Exception {
        SecureVerificationService service = mock(SecureVerificationService.class);
        when(service.verify(eq(7), any(), any())).thenReturn(
                SecureVerificationResult.success(new SecureVerificationView(true, 1_300L)));
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));

        mockMvc(service).perform(post("/api/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"2fa\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("验证成功"))
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.expires_at").value(1300));
    }

    private MockMvc mockMvc(SecureVerificationService service) {
        return MockMvcBuilders.standaloneSetup(new SecureVerificationController(service))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();
    }
}
