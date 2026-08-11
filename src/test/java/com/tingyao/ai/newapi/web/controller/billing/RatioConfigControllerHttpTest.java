package com.tingyao.ai.newapi.web.controller.billing;

import com.tingyao.ai.newapi.domain.billing.model.RatioExportSnapshot;
import com.tingyao.ai.newapi.domain.billing.query.RatioExportService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RatioConfigControllerHttpTest {

    @Test
    void returnsForbiddenWhenExposureIsDisabled() throws Exception {
        RatioExportService service = mock(RatioExportService.class);
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate("ratio_config.not_enabled")).thenReturn("倍率配置接口未启用");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new RatioConfigController(service, i18nService)).build();

        mockMvc.perform(get("/api/ratio_config"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("倍率配置接口未启用"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void returnsOnlyFivePublicCategoriesWhenEnabled() throws Exception {
        RatioExportService service = mock(RatioExportService.class);
        when(service.isExposeEnabled()).thenReturn(true);
        when(service.getExposedData()).thenReturn(new RatioExportSnapshot(
                Map.of("model-a", BigDecimal.ONE), Map.of(), Map.of(), Map.of(), Map.of()));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new RatioConfigController(service, mock(I18nService.class))).build();

        mockMvc.perform(get("/api/ratio_config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""))
                .andExpect(jsonPath("$.data.model_ratio.model-a").value(1))
                .andExpect(jsonPath("$.data.completion_ratio").isMap())
                .andExpect(jsonPath("$.data.cache_ratio").isMap())
                .andExpect(jsonPath("$.data.create_cache_ratio").isMap())
                .andExpect(jsonPath("$.data.model_price").isMap())
                .andExpect(jsonPath("$.data.image_ratio").doesNotExist())
                .andExpect(jsonPath("$.data.billing_mode").doesNotExist());
    }
}
