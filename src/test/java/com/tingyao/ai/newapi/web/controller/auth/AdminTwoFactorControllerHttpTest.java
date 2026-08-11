package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.security.twofactor.AdminTwoFactorService;
import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatsView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminTwoFactorControllerHttpTest {

    private final AdminTwoFactorService service = mock(AdminTwoFactorService.class);
    private final I18nService i18nService = mock(I18nService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminTwoFactorController(service, i18nService)).build();
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void statsUseGoResponseFieldNames() throws Exception {
        when(service.getStats()).thenReturn(TwoFactorOperationResult.success(
                "", new TwoFactorStatsView(10, 4, "40.0%")));

        mockMvc.perform(get("/api/user/2fa/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.total_users").value(10))
                .andExpect(jsonPath("$.data.enabled_users").value(4))
                .andExpect(jsonPath("$.data.enabled_rate").value("40.0%"));
    }

    @Test
    void malformedUserIdReturnsHttp200BusinessFailure() throws Exception {
        when(i18nService.translate(I18nMessageKeys.TWOFA_ADMIN_USER_ID_INVALID))
                .thenReturn("Invalid user ID format");

        mockMvc.perform(delete("/api/user/not-a-number/2fa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid user ID format"));
    }

    @Test
    void forceDisablePassesAuthenticatedActorToService() throws Exception {
        AuthContext actor = new AuthContext(1, "root", "Root", AuthConstants.ROLE_ROOT_USER,
                AuthConstants.USER_STATUS_ENABLED, "default", false);
        AuthContextHolder.set(actor);
        when(service.forceDisable(7, actor)).thenReturn(TwoFactorOperationResult.success(
                I18nMessageKeys.TWOFA_ADMIN_DISABLE_SUCCESS, null));
        when(i18nService.translate(I18nMessageKeys.TWOFA_ADMIN_DISABLE_SUCCESS, Map.of()))
                .thenReturn("Disabled");

        mockMvc.perform(delete("/api/user/7/2fa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Disabled"));

        verify(service).forceDisable(7, actor);
    }
}
