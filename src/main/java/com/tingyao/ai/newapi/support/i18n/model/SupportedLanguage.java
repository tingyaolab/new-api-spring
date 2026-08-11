package com.tingyao.ai.newapi.support.i18n.model;

import java.util.Locale;

/** Go 后端支持的三种界面语言。 */
public enum SupportedLanguage {

    /** 英语，也是未知语言的兜底值。 */
    ENGLISH("en", Locale.ENGLISH),

    /** 简体中文。 */
    SIMPLIFIED_CHINESE("zh-CN", Locale.SIMPLIFIED_CHINESE),

    /** 繁体中文。 */
    TRADITIONAL_CHINESE("zh-TW", Locale.TRADITIONAL_CHINESE);

    private final String languageCode;
    private final Locale locale;

    SupportedLanguage(String languageCode, Locale locale) {
        this.languageCode = languageCode;
        this.locale = locale;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public Locale getLocale() {
        return locale;
    }

    /** 语言归一化顺序与 Go normalizeLang 保持一致。 */
    public static SupportedLanguage normalize(String rawLanguage) {
        String language = rawLanguage == null ? "" : rawLanguage.trim().toLowerCase(Locale.ROOT);
        if (language.startsWith("zh-tw")) {
            return TRADITIONAL_CHINESE;
        }
        if (language.startsWith("zh")) {
            return SIMPLIFIED_CHINESE;
        }
        if (language.startsWith("en")) {
            return ENGLISH;
        }
        return ENGLISH;
    }
}
