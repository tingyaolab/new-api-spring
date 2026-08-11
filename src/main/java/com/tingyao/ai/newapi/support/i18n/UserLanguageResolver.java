package com.tingyao.ai.newapi.support.i18n;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.model.SupportedLanguage;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;
import java.util.Optional;

/** 解析当前用户设置，并在缺失时回退请求语言。 */
@Component
public class UserLanguageResolver {

    private static final Logger log = LoggerFactory.getLogger(UserLanguageResolver.class);

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final AcceptLanguageLocaleResolver acceptLanguageLocaleResolver;

    public UserLanguageResolver(UserRepository userRepository,
                                ObjectMapper objectMapper,
                                AcceptLanguageLocaleResolver acceptLanguageLocaleResolver) {
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.acceptLanguageLocaleResolver = acceptLanguageLocaleResolver;
    }

    /** 用户设置优先级高于 Accept-Language，与 Go GetLangFromContext 一致。 */
    public Locale resolveCurrentLocale() {
        Optional<String> userLanguage = resolveAuthenticatedUserLanguage();
        if (userLanguage.isPresent()) {
            return SupportedLanguage.normalize(userLanguage.get()).getLocale();
        }

        HttpServletRequest request = resolveCurrentRequest();
        return acceptLanguageLocaleResolver.resolveLocale(request);
    }

    private Optional<String> resolveAuthenticatedUserLanguage() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null || authContext.getUserId() <= 0) {
            return Optional.empty();
        }
        try {
            return userRepository.findById(authContext.getUserId())
                    .map(UserEntity::getSetting)
                    .flatMap(this::readLanguage);
        } catch (RuntimeException exception) {
            // 语言偏好读取失败不能覆盖原始业务响应。
            log.warn("Failed to resolve user language, userId={}, reason={}",
                    authContext.getUserId(), exception.getMessage());
            return Optional.empty();
        }
    }

    private Optional<String> readLanguage(String setting) {
        if (setting == null || setting.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode languageNode = objectMapper.readTree(setting).path("language");
            String language = languageNode.isTextual() ? languageNode.asText().trim() : "";
            return language.isEmpty() ? Optional.empty() : Optional.of(language);
        } catch (Exception exception) {
            log.warn("Failed to parse user language setting, reason={}", exception.getMessage());
            return Optional.empty();
        }
    }

    private HttpServletRequest resolveCurrentRequest() {
        if (org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes requestAttributes) {
            return requestAttributes.getRequest();
        }
        return null;
    }
}
