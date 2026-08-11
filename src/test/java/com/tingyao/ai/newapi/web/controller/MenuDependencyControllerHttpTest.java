package com.tingyao.ai.newapi.web.controller;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.prefill.PrefillGroupService;
import com.tingyao.ai.newapi.domain.user.security.UserSecurityStatusService;
import com.tingyao.ai.newapi.web.controller.group.GroupController;
import com.tingyao.ai.newapi.web.controller.prefill.PrefillGroupController;
import com.tingyao.ai.newapi.web.controller.user.UserSecurityStatusController;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupView;
import com.tingyao.ai.newapi.web.dto.user.PasskeyStatusView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatusView;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MenuDependencyControllerHttpTest {

    @Test
    void shouldAcceptGroupAndPrefillRoutesWithoutTrailingSlash() throws Exception {
        BillingRatioService billingRatioService = mock(BillingRatioService.class);
        when(billingRatioService.listConfiguredGroups()).thenReturn(List.of("default", "vip"));
        PrefillGroupService prefillGroupService = mock(PrefillGroupService.class);
        when(prefillGroupService.list("model")).thenReturn(List.of(
                new PrefillGroupView(1, "常用模型", "model", null, null, 1L, 2L)
        ));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new GroupController(billingRatioService),
                new PrefillGroupController(prefillGroupService)
        ).build();

        mockMvc.perform(get("/api/group/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("default"));
        mockMvc.perform(get("/api/prefill_group").param("type", "model"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("常用模型"));

        verify(prefillGroupService).list("model");
    }

    @Test
    void shouldAcceptCurrentUserSecurityStatusRoutes() throws Exception {
        UserSecurityStatusService userSecurityStatusService = mock(UserSecurityStatusService.class);
        when(userSecurityStatusService.getTwoFactorStatus(7)).thenReturn(new TwoFactorStatusView(false, false, null));
        when(userSecurityStatusService.getPasskeyStatus(7)).thenReturn(new PasskeyStatusView(false, null));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new UserSecurityStatusController(userSecurityStatusService)
        ).build();
        AuthContextHolder.set(new AuthContext(7, "admin", "Admin", 10, 1, "default", false));
        try {
            mockMvc.perform(get("/api/user/2fa/status"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(false));
            mockMvc.perform(get("/api/user/passkey"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(false));
        } finally {
            AuthContextHolder.clear();
        }
    }
}
