package com.tingyao.ai.newapi.web.controller.subscription;

import com.tingyao.ai.newapi.domain.subscription.admin.SubscriptionAdministrationLogService;
import com.tingyao.ai.newapi.domain.subscription.admin.SubscriptionAdministrationService;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionAdministrationResult;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionResetResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.web.converter.subscription.SubscriptionViewConverter;
import com.tingyao.ai.newapi.web.dto.subscription.self.SubscriptionRecordView;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SubscriptionUserAdminControllerHttpTest {

    @Test
    void shouldMapAllGoAdministratorSubscriptionRoutes() throws Exception {
        SubscriptionAdministrationService administrationService = mock(SubscriptionAdministrationService.class);
        SubscriptionAdministrationLogService logService = mock(SubscriptionAdministrationLogService.class);
        SubscriptionViewConverter viewConverter = mock(SubscriptionViewConverter.class);
        SubscriptionAdministrationResult emptyResult = new SubscriptionAdministrationResult(null);
        SubscriptionResetResult resetResult = new SubscriptionResetResult(
                2, 1, 1, 1, true, "Professional", List.of(7));
        when(administrationService.bindSubscription(7, 2)).thenReturn(emptyResult);
        when(administrationService.createUserSubscription(7, 2)).thenReturn(emptyResult);
        when(administrationService.listUserSubscriptions(7)).thenReturn(List.of(new UserSubscriptionEntity()));
        when(viewConverter.toSubscriptionRecords(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of());
        when(administrationService.resetUserSubscriptionsByPlan(7, 2, true)).thenReturn(resetResult);
        when(administrationService.resetPlanSubscriptions(2, true)).thenReturn(resetResult);
        when(administrationService.invalidateUserSubscription(9)).thenReturn(emptyResult);
        when(administrationService.deleteUserSubscription(9)).thenReturn(emptyResult);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new SubscriptionUserAdminController(
                administrationService, logService, viewConverter)).build();

        mockMvc.perform(post("/api/subscription/admin/bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\":7,\"plan_id\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/subscription/admin/users/7/subscriptions"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/subscription/admin/users/7/subscriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan_id\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/subscription/admin/users/7/subscriptions/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan_id\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan_id").value(2))
                .andExpect(jsonPath("$.data.advance_reset_time").value(true));
        mockMvc.perform(post("/api/subscription/admin/plans/2/subscriptions/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/subscription/admin/user_subscriptions/9/invalidate"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/subscription/admin/user_subscriptions/9"))
                .andExpect(status().isOk());

        verify(administrationService).bindSubscription(7, 2);
        verify(administrationService).createUserSubscription(7, 2);
        verify(administrationService).listUserSubscriptions(7);
        verify(administrationService).resetUserSubscriptionsByPlan(7, 2, true);
        verify(administrationService).resetPlanSubscriptions(2, true);
        verify(administrationService).invalidateUserSubscription(9);
        verify(administrationService).deleteUserSubscription(9);
        verify(logService, times(2)).recordQuotaReset(resetResult);
    }
}
