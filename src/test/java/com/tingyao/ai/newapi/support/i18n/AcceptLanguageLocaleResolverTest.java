package com.tingyao.ai.newapi.support.i18n;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class AcceptLanguageLocaleResolverTest {

    private final AcceptLanguageLocaleResolver localeResolver = new AcceptLanguageLocaleResolver();

    @Test
    void resolvesOnlyFirstAcceptLanguageEntry() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "zh-TW;q=0.9,en;q=0.8");

        assertThat(localeResolver.resolveLocale(request)).isEqualTo(Locale.TRADITIONAL_CHINESE);
    }

    @Test
    void fallsBackToEnglishForUnsupportedLanguage() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "fr-FR,zh-CN;q=0.9");

        assertThat(localeResolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);
    }
}
