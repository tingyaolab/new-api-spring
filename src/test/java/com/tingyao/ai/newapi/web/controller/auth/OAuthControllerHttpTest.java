package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthEmailBindingService;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthCallbackService;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthStateGenerator;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthCallbackResult;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;

import java.util.Map;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OAuthControllerHttpTest {

    private OAuthStateGenerator stateGenerator;
    private OAuthEmailBindingService emailBindingService;
    private OAuthCallbackService callbackService;
    private I18nService i18nService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        stateGenerator = mock(OAuthStateGenerator.class);
        emailBindingService = mock(OAuthEmailBindingService.class);
        callbackService = mock(OAuthCallbackService.class);
        i18nService = mock(I18nService.class);
        OAuthController controller = new OAuthController(
                stateGenerator,
                new UserSessionService(),
                emailBindingService,
                callbackService,
                i18nService,
                new ObjectMapper()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void stateRouteStoresStateAndAffiliateCodeInSession() throws Exception {
        when(stateGenerator.generate()).thenReturn("a1B2c3D4e5F6");
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/api/oauth/state").param("aff", "AB12").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("a1B2c3D4e5F6"));

        assertThat(session.getAttribute(AuthConstants.SESSION_OAUTH_STATE)).isEqualTo("a1B2c3D4e5F6");
        assertThat(session.getAttribute(AuthConstants.SESSION_AFFILIATE_CODE)).isEqualTo("AB12");
    }

    @Test
    void emptyAffiliateCodeKeepsExistingSessionValue() throws Exception {
        when(stateGenerator.generate()).thenReturn("f6E5d4C3b2A1");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthConstants.SESSION_AFFILIATE_CODE, "EXISTING");

        mockMvc.perform(get("/api/oauth/state").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("f6E5d4C3b2A1"));

        assertThat(session.getAttribute(AuthConstants.SESSION_AFFILIATE_CODE)).isEqualTo("EXISTING");
    }

    @Test
    void malformedEmailBindJsonReturnsLocalizedHttp200Failure() throws Exception {
        when(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS)).thenReturn("Invalid parameters");

        mockMvc.perform(post("/api/oauth/email/bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid parameters"));

        verify(emailBindingService, never()).bind(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void callbackPreservesGoUnknownProviderHttpStatus() throws Exception {
        when(callbackService.handle(
                org.mockito.ArgumentMatchers.eq("missing"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("state"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(OAuthCallbackResult.failure(
                I18nMessageKeys.OAUTH_UNKNOWN_PROVIDER, Map.of(), HttpStatus.BAD_REQUEST));
        when(i18nService.translate(I18nMessageKeys.OAUTH_UNKNOWN_PROVIDER, Map.of()))
                .thenReturn("Unknown OAuth provider");

        mockMvc.perform(get("/api/oauth/missing").param("state", "state"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Unknown OAuth provider"));
    }
}
