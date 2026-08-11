package com.tingyao.ai.newapi.web.controller.option;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import com.tingyao.ai.newapi.domain.systemsetting.SystemSettingCommandService;
import com.tingyao.ai.newapi.domain.systemsetting.SystemSettingQueryService;
import com.tingyao.ai.newapi.domain.systemsetting.validation.ThemeOptionUpdateValidator;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.OptionUpdateRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OptionControllerThemeValidationTest {

    @Test
    void returnsLocalizedGoCompatibleFailureForUnsupportedTheme() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OptionService optionService = mock(OptionService.class);
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(I18nMessageKeys.OPTION_THEME_INVALID, Map.of()))
                .thenReturn("Invalid theme value");
        SystemSettingCommandService commandService = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class), new ThemeOptionUpdateValidator());
        OptionController controller = new OptionController(
                mock(SystemSettingQueryService.class), commandService,
                mock(ChannelAffinityObservationService.class), i18nService, new ClientIpResolver());
        OptionUpdateRequest request = new OptionUpdateRequest();
        request.setKey(ThemeOptionKeys.FRONTEND);
        request.setValue(objectMapper.readTree("\"unsupported\""));

        ApiResponse<Void> response = controller.updateOption(request);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getMessage()).isEqualTo("Invalid theme value");
        verify(i18nService).translate(I18nMessageKeys.OPTION_THEME_INVALID, Map.of());
    }
}
