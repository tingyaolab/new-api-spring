package com.tingyao.ai.newapi.support.i18n;

import com.tingyao.ai.newapi.support.i18n.config.I18nConfig;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class I18nServiceTest {

    private final UserLanguageResolver languageResolver = mock(UserLanguageResolver.class);
    private final I18nService i18nService = new I18nService(
            new I18nConfig().messageSource(),
            languageResolver
    );

    @Test
    void translatesAllSupportedLanguages() {
        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.ENGLISH);
        assertThat(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS))
                .isEqualTo("Invalid parameters");

        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
        assertThat(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS))
                .isEqualTo("无效的参数");

        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.TRADITIONAL_CHINESE);
        assertThat(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS))
                .isEqualTo("無效的參數");
    }

    @Test
    void rendersGoStyleNamedTemplateData() {
        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.ENGLISH);

        String message = i18nService.translate(
                I18nMessageKeys.COMMON_BATCH_TOO_MANY,
                Map.of("Max", 100)
        );

        assertThat(message).isEqualTo("Too many items in batch request, maximum is 100");
    }

    @Test
    void returnsMessageKeyWhenTranslationIsMissing() {
        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.ENGLISH);

        assertThat(i18nService.translate("missing.message.key")).isEqualTo("missing.message.key");
    }
}
