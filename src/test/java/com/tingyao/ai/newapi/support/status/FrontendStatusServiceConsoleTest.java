package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceConsoleTest {

    private OptionService optionService;
    private FrontendStatusService frontendStatusService;

    @BeforeEach
    void setUp() {
        SetupStateService setupStateService = mock(SetupStateService.class);
        when(setupStateService.getCurrentSnapshot()).thenReturn(new SetupStateSnapshot(true, true));
        optionService = mock(OptionService.class);
        ObjectMapper objectMapper = new ObjectMapper();
        frontendStatusService = new FrontendStatusService(
                new NewApiProperties(), setupStateService, optionService, objectMapper,
                new ConsoleStatusContentResolver(objectMapper), new PasskeyStatusSettingsResolver());
    }

    @Test
    void usesCurrentConsoleSwitchesInsteadOfLegacyCamelCaseKeys() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ConsoleOptionKeys.API_INFO_ENABLED, "false");
        values.put(ConsoleOptionKeys.ANNOUNCEMENTS_ENABLED, "false");
        values.put(ConsoleOptionKeys.FAQ_ENABLED, "false");
        values.put("ApiInfoEnabled", "true");
        values.put("AnnouncementsEnabled", "true");
        values.put("FAQEnabled", "true");
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(values));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status)
                .containsEntry("api_info_enabled", false)
                .containsEntry("announcements_enabled", false)
                .containsEntry("faq_enabled", false)
                .doesNotContainKeys("api_info", "announcements", "faq");
    }

    @Test
    void returnsStructuredConsoleContentAndSortsAnnouncementsStably() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ConsoleOptionKeys.API_INFO,
                "[{\"url\":\"https://api.example.com\",\"route\":\"main\",\"description\":\"Main API\"}]");
        values.put(ConsoleOptionKeys.ANNOUNCEMENTS,
                "[{\"id\":\"old\",\"publishDate\":\"2026-01-01T00:00:00Z\"},"
                        + "{\"id\":\"new-first\",\"publishDate\":\"2026-02-01T00:00:00+08:00\"},"
                        + "{\"id\":\"new-second\",\"publishDate\":\"2026-02-01T00:00:00+08:00\"}]");
        values.put(ConsoleOptionKeys.FAQ, "[{\"question\":\"Q\",\"answer\":\"A\"}]");
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(values));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("api_info")).isInstanceOf(List.class);
        List<Map<String, Object>> apiInfo = (List<Map<String, Object>>) status.get("api_info");
        assertThat(apiInfo).hasSize(1);
        assertThat(apiInfo.getFirst()).containsEntry("route", "main");
        assertThat((List<Map<String, Object>>) status.get("announcements"))
                .extracting(item -> item.get("id"))
                .containsExactly("new-first", "new-second", "old");
        List<Map<String, Object>> faq = (List<Map<String, Object>>) status.get("faq");
        assertThat(faq).hasSize(1);
        assertThat(faq.getFirst()).containsEntry("answer", "A");
    }

    @Test
    void returnsEmptyArraysForEmptyConsoleContent() {
        when(optionService.getCurrentSnapshot()).thenReturn(OptionSnapshot.empty());

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status)
                .containsEntry("api_info_enabled", true)
                .containsEntry("announcements_enabled", true)
                .containsEntry("faq_enabled", true);
        assertThat(status.get("api_info")).isEqualTo(List.of());
        assertThat(status.get("announcements")).isEqualTo(List.of());
        assertThat(status.get("faq")).isEqualTo(List.of());
    }

    @Test
    void keepsGoCompatibilityForHistoricalInvalidConsoleContent() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ConsoleOptionKeys.API_INFO, "invalid-json");
        values.put(ConsoleOptionKeys.ANNOUNCEMENTS,
                "[{\"id\":\"invalid-first\",\"publishDate\":\"invalid-date\"},"
                        + "{\"id\":\"missing-second\"}]");
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(values));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status).containsEntry("api_info", null);
        assertThat((List<Map<String, Object>>) status.get("announcements"))
                .extracting(item -> item.get("id"))
                .containsExactly("invalid-first", "missing-second");
    }
}
