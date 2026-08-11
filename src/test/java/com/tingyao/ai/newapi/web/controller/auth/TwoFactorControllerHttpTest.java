package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.security.twofactor.TwoFactorLoginService;
import com.tingyao.ai.newapi.domain.security.twofactor.TwoFactorManagementService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TwoFactorControllerHttpTest {

    @Test
    void malformedLoginJsonReturnsLocalizedHttp200Failure() throws Exception {
        TwoFactorLoginService loginService = mock(TwoFactorLoginService.class);
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS)).thenReturn("Invalid parameters");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TwoFactorController(
                loginService,
                mock(TwoFactorManagementService.class),
                i18nService,
                new ObjectMapper()
        )).build();

        mockMvc.perform(post("/api/user/login/2fa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid parameters"));

        verify(loginService, never()).login(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any()
        );
    }
}
