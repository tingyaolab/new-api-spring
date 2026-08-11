package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.domain.uptime.UptimeKumaService;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeGroupResult;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeMonitor;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UptimeKumaControllerHttpTest {

    private UptimeKumaService uptimeKumaService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        uptimeKumaService = mock(UptimeKumaService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new UptimeKumaController(uptimeKumaService)).build();
    }

    @Test
    void exposesPublicGoCompatibleStatusEnvelope() throws Exception {
        UptimeMonitor monitor = new UptimeMonitor("API", 0.9995D, 1, null);
        when(uptimeKumaService.getStatus())
                .thenReturn(List.of(new UptimeGroupResult("Core", List.of(monitor))));

        mockMvc.perform(get("/api/uptime/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""))
                .andExpect(jsonPath("$.data[0].categoryName").value("Core"))
                .andExpect(jsonPath("$.data[0].monitors[0].name").value("API"))
                .andExpect(jsonPath("$.data[0].monitors[0].uptime").value(0.9995D))
                .andExpect(jsonPath("$.data[0].monitors[0].status").value(1))
                .andExpect(jsonPath("$.data[0].monitors[0].group").doesNotExist());
    }
}
