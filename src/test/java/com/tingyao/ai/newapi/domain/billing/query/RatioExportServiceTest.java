package com.tingyao.ai.newapi.domain.billing.query;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.model.RatioExportSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RatioExportServiceTest {

    @Test
    void getExposedDataReturnsOnlyPublicRatioCategories() {
        OptionService optionService = mock(OptionService.class);
        DefaultModelRatioProvider defaultProvider = mock(DefaultModelRatioProvider.class);
        when(optionService.getValue("ModelRatio")).thenReturn(Optional.of("{\"model-a\":2}"));
        when(optionService.getValue("CompletionRatio")).thenReturn(Optional.of("{\"model-a\":3}"));
        when(optionService.getValue("CacheRatio")).thenReturn(Optional.of("{\"model-a\":0.5}"));
        when(optionService.getValue("CreateCacheRatio")).thenReturn(Optional.of("{}"));
        when(optionService.getValue("ModelPrice")).thenReturn(Optional.of("{\"image-a\":0.04}"));
        RatioExportService service = new RatioExportService(optionService, defaultProvider, new ObjectMapper());

        RatioExportSnapshot snapshot = service.getExposedData();

        assertThat(snapshot.getModelRatio()).containsEntry("model-a", new java.math.BigDecimal("2"));
        assertThat(snapshot.getCompletionRatio()).containsKey("model-a");
        assertThat(snapshot.getCacheRatio()).containsKey("model-a");
        assertThat(snapshot.getCreateCacheRatio()).isEmpty();
        assertThat(snapshot.getModelPrice()).containsKey("image-a");
    }

    @Test
    void isExposeEnabledDefaultsToFalse() {
        OptionService optionService = mock(OptionService.class);
        RatioExportService service = new RatioExportService(
                optionService, mock(DefaultModelRatioProvider.class), new ObjectMapper());

        assertThat(service.isExposeEnabled()).isFalse();
    }
}
