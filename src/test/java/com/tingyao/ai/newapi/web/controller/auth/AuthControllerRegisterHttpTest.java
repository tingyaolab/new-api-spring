package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationService;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.web.controller.auth.AuthController;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerRegisterHttpTest {

    @Test
    void registerRouteAcceptsFrontendPayload() throws Exception {
        AuthService authService = mock(AuthService.class);
        UserRegistrationService userRegistrationService = mock(UserRegistrationService.class);
        I18nService i18nService = mock(I18nService.class);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new AuthController(authService, userRegistrationService, i18nService)
        ).build();

        mockMvc.perform(post("/api/user/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"password1\",\"aff_code\":\"A1b2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""));

        verify(userRegistrationService).register(any());
    }
}
