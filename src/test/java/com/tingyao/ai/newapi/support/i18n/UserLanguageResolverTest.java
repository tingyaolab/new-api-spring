package com.tingyao.ai.newapi.support.i18n;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserLanguageResolverTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserLanguageResolver languageResolver = new UserLanguageResolver(
            userRepository,
            new ObjectMapper(),
            new AcceptLanguageLocaleResolver()
    );

    @AfterEach
    void clearContexts() {
        AuthContextHolder.clear();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void authenticatedUserSettingOverridesAcceptLanguage() {
        setRequestLanguage("en-US");
        AuthContextHolder.set(authContext(7));
        UserEntity userEntity = new UserEntity();
        userEntity.setSetting("{\"language\":\"zh-TW\"}");
        when(userRepository.findById(7)).thenReturn(Optional.of(userEntity));

        assertThat(languageResolver.resolveCurrentLocale()).isEqualTo(Locale.TRADITIONAL_CHINESE);
    }

    @Test
    void requestLanguageIsUsedWhenUserHasNoPreference() {
        setRequestLanguage("zh-CN, en;q=0.8");

        assertThat(languageResolver.resolveCurrentLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void repositoryFailureFallsBackToRequestLanguage() {
        setRequestLanguage("zh-CN");
        AuthContextHolder.set(authContext(9));
        when(userRepository.findById(9)).thenThrow(new IllegalStateException("database unavailable"));

        assertThat(languageResolver.resolveCurrentLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
    }

    private void setRequestLanguage(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", acceptLanguage);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(request)
        );
    }

    private AuthContext authContext(int userId) {
        return new AuthContext(userId, "user", "User", 1, 1, "default", false);
    }
}
