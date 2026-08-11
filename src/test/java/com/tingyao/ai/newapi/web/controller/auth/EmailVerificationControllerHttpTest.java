package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.domain.auth.email.model.EmailVerificationResult;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmailVerificationControllerHttpTest {

    @Test
    void returnsGoCompatibleBusinessFailureForInvalidEmail() throws Exception {
        EmailVerificationService service = mock(EmailVerificationService.class);
        when(service.sendVerificationCode("invalid")).thenReturn(EmailVerificationResult.failure("Invalid parameters"));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new EmailVerificationController(service)).build();

        mockMvc.perform(get("/api/verification").param("email", "invalid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid parameters"));
    }
}
