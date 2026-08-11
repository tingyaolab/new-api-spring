package com.tingyao.ai.newapi.domain.uptime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeKumaGroupConfig;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UptimeKumaSettingsResolverTest {

    private OptionService optionService;
    private UptimeKumaSettingsResolver resolver;

    @BeforeEach
    void setUp() {
        optionService = mock(OptionService.class);
        resolver = new UptimeKumaSettingsResolver(optionService, new ObjectMapper());
    }

    @Test
    void readsGroupsWithoutConsultingFrontendEnabledOption() {
        when(optionService.getValue(ConsoleOptionKeys.UPTIME_KUMA_GROUPS))
                .thenReturn(Optional.of("[{\"id\":9,\"categoryName\":\"Core\","
                        + "\"url\":\"http://127.0.0.1:3001/\",\"slug\":\"main\"}]"));

        List<UptimeKumaGroupConfig> groups = resolver.resolve();

        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).getCategoryName()).isEqualTo("Core");
        assertThat(groups.get(0).getUrl()).isEqualTo("http://127.0.0.1:3001/");
        assertThat(groups.get(0).getSlug()).isEqualTo("main");
        verify(optionService, never()).getValue(ConsoleOptionKeys.UPTIME_KUMA_ENABLED);
    }

    @Test
    void returnsEmptyListForInvalidOrNonArrayConfiguration() {
        when(optionService.getValue(ConsoleOptionKeys.UPTIME_KUMA_GROUPS))
                .thenReturn(Optional.of("not-json"), Optional.of("{}"));

        assertThat(resolver.resolve()).isEmpty();
        assertThat(resolver.resolve()).isEmpty();
    }

    @Test
    void preservesArrayPositionForNonObjectGroupLikeGo() {
        when(optionService.getValue(ConsoleOptionKeys.UPTIME_KUMA_GROUPS))
                .thenReturn(Optional.of("[1]"));

        List<UptimeKumaGroupConfig> groups = resolver.resolve();

        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).getCategoryName()).isEmpty();
        assertThat(groups.get(0).getUrl()).isEmpty();
        assertThat(groups.get(0).getSlug()).isEmpty();
    }
}
