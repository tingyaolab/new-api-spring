package com.tingyao.ai.newapi.web.controller.ranking;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.domain.ranking.RankingQueryService;
import com.tingyao.ai.newapi.web.dto.ranking.ModelHistoryView;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import com.tingyao.ai.newapi.web.dto.ranking.VendorShareHistoryView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RankingControllerHttpTest {

    private RankingQueryService rankingQueryService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        rankingQueryService = mock(RankingQueryService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new RankingController(rankingQueryService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();
    }

    @Test
    void shouldServeWeekRankingsRoute() throws Exception {
        RankingsView emptySnapshot = new RankingsView(
                List.of(), List.of(), List.of(), List.of(),
                new ModelHistoryView(List.of(), List.of(), 0),
                new VendorShareHistoryView(List.of(), List.of(), 0)
        );
        when(rankingQueryService.query("week")).thenReturn(emptySnapshot);

        mockMvc.perform(get("/api/rankings").param("period", "week"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.models").isArray())
                .andExpect(jsonPath("$.data.vendors").isArray())
                .andExpect(jsonPath("$.data.models_history.buckets").value(0))
                .andExpect(jsonPath("$.data.vendor_share_history.buckets").value(0));

        verify(rankingQueryService).query("week");
    }
}
