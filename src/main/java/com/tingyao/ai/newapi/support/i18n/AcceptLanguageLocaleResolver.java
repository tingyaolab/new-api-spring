package com.tingyao.ai.newapi.support.i18n;

import com.tingyao.ai.newapi.support.i18n.model.SupportedLanguage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.LocaleResolver;

import java.util.Locale;

/** 按 Go ParseAcceptLanguage 规则解析请求语言。 */
public class AcceptLanguageLocaleResolver implements LocaleResolver {

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        if (request == null) {
            return SupportedLanguage.ENGLISH.getLocale();
        }
        return resolveHeader(request.getHeader("Accept-Language"));
    }

    /** 只读取首个语言标签，并忽略其质量参数。 */
    public Locale resolveHeader(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return SupportedLanguage.ENGLISH.getLocale();
        }

        String firstLanguage = acceptLanguage.split(",", -1)[0].trim();
        int qualityIndex = firstLanguage.indexOf(';');
        if (qualityIndex > 0) {
            firstLanguage = firstLanguage.substring(0, qualityIndex);
        }
        return SupportedLanguage.normalize(firstLanguage).getLocale();
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException("Request locale cannot be changed by the backend");
    }
}
