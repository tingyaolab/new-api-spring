package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.domain.checkin.CheckinService;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinResultView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatsView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatusView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CheckinControllerHttpTest {

    @AfterEach
    void clearAuthContext() {
        AuthContextHolder.clear();
    }

    @Test
    void getStatusUsesVerifiedCheckinRouteAndCurrentUser() throws Exception {
        CheckinService checkinService = mock(CheckinService.class);
        CheckinStatsView statsView = new CheckinStatsView(0L, 0L, 0, false, List.of());
        when(checkinService.getStatus(7, "2026-07"))
                .thenReturn(new CheckinStatusView(true, 1000, 10000, statsView));
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));

        MockMvc mockMvc = mockMvc(checkinService);

        mockMvc.perform(get("/api/user/checkin").param("month", "2026-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.stats.checked_in_today").value(false));

        verify(checkinService).getStatus(7, "2026-07");
    }

    @Test
    void performCheckinReturnsGoCompatibleSuccessPayload() throws Exception {
        CheckinService checkinService = mock(CheckinService.class);
        when(checkinService.performCheckin(7, "alice"))
                .thenReturn(new CheckinResultView(2000, "2026-07-22"));
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));

        MockMvc mockMvc = mockMvc(checkinService);

        mockMvc.perform(post("/api/user/checkin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("签到成功"))
                .andExpect(jsonPath("$.data.quota_awarded").value(2000))
                .andExpect(jsonPath("$.data.checkin_date").value("2026-07-22"));

        verify(checkinService).performCheckin(7, "alice");
    }

    private MockMvc mockMvc(CheckinService checkinService) {
        // standaloneSetup 不会自动加载应用的 Jackson Bean。
        return MockMvcBuilders.standaloneSetup(new CheckinController(checkinService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();
    }
}
