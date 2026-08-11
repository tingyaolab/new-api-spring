package com.tingyao.ai.newapi.support.i18n.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SupportedLanguageTest {

    @Test
    void normalizesLanguagesLikeGoBackend() {
        assertThat(SupportedLanguage.normalize("zh-TW")).isEqualTo(SupportedLanguage.TRADITIONAL_CHINESE);
        assertThat(SupportedLanguage.normalize("zh-HK")).isEqualTo(SupportedLanguage.SIMPLIFIED_CHINESE);
        assertThat(SupportedLanguage.normalize("en-US")).isEqualTo(SupportedLanguage.ENGLISH);
        assertThat(SupportedLanguage.normalize("fr")).isEqualTo(SupportedLanguage.ENGLISH);
        assertThat(SupportedLanguage.normalize(null)).isEqualTo(SupportedLanguage.ENGLISH);
    }
}
