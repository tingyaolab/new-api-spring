package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiSettingsResolverTest {

    @Test
    void resolvesGoCompatibleGeminiSettingsAndDefaults() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("gemini")).thenReturn(Optional.of("""
                {"version_settings":{"default":"v1beta","gemini-2.5-pro":"v1"},
                 "safety_settings":{"default":"OFF","HARM_CATEGORY_HATE_SPEECH":"BLOCK_ONLY_HIGH"},
                 "supported_imagine_models":["gemini-image"]}
                """));
        GeminiSettingsResolver resolver = new GeminiSettingsResolver(optionService, new ObjectMapper());

        assertThat(resolver.resolveApiVersion("gemini-2.5-pro")).isEqualTo("v1");
        assertThat(resolver.resolveApiVersion("gemini-unknown")).isEqualTo("v1beta");
        assertThat(resolver.resolveSafetyThreshold("HARM_CATEGORY_HATE_SPEECH")).isEqualTo("BLOCK_ONLY_HIGH");
        assertThat(resolver.resolveSafetyThreshold("HARM_CATEGORY_DANGEROUS_CONTENT")).isEqualTo("OFF");
        assertThat(resolver.isImagineModel("gemini-image")).isTrue();
        assertThat(resolver.isImagineModel("gemini-text")).isFalse();
    }

    @Test
    void fallsBackToGoDefaultsWhenGeminiSettingsAreUnavailable() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("gemini")).thenReturn(Optional.empty());
        GeminiSettingsResolver resolver = new GeminiSettingsResolver(optionService, new ObjectMapper());

        assertThat(resolver.resolveApiVersion("gemini-2.5-pro")).isEqualTo("v1beta");
        assertThat(resolver.resolveSafetyThreshold("HARM_CATEGORY_HARASSMENT")).isEqualTo("OFF");
    }
}
