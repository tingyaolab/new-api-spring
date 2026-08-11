package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.token.key.TokenConstants;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenAuthServiceTest {

    private final TokenRepository tokenRepository = mock(TokenRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TokenHashService tokenHashService = mock(TokenHashService.class);
    private final TokenKeyCodec tokenKeyCodec = mock(TokenKeyCodec.class);
    private final TokenIpRestrictionPolicy tokenIpRestrictionPolicy = mock(TokenIpRestrictionPolicy.class);
    private final TokenGroupRestrictionPolicy tokenGroupRestrictionPolicy = mock(TokenGroupRestrictionPolicy.class);
    private final TokenAuthService tokenAuthService = new TokenAuthService(
            tokenRepository,
            userRepository,
            tokenHashService,
            tokenKeyCodec,
            tokenIpRestrictionPolicy,
            tokenGroupRestrictionPolicy
    );

    @Test
    void extractTokenReadsGeminiHeaderOnGeminiModelPath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1beta/models");
        request.addHeader("x-goog-api-key", " sk-gemini-header ");

        Optional<String> token = tokenAuthService.extractToken(request);

        assertThat(token).contains("sk-gemini-header");
    }

    @Test
    void extractTokenReadsGeminiQueryKeyOnGeminiOpenAiModelsPath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1beta/openai/models");
        request.setParameter("key", " sk-gemini-query ");

        Optional<String> token = tokenAuthService.extractToken(request);

        assertThat(token).contains("sk-gemini-query");
    }

    @Test
    void extractTokenPrefersGeminiHeaderOverAuthorizationOnGeminiPath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1beta/models");
        request.addHeader(AuthConstants.HEADER_AUTHORIZATION, "Bearer sk-authorization");
        request.addHeader("x-goog-api-key", "sk-gemini-header");

        Optional<String> token = tokenAuthService.extractToken(request);

        assertThat(token).contains("sk-gemini-header");
    }

    @Test
    void extractTokenKeepsLegacyEnginesPathOnStandardAuthentication() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/engines/text-embedding-004/embeddings");
        request.addHeader(AuthConstants.HEADER_AUTHORIZATION, "Bearer sk-authorization");
        request.addHeader("x-goog-api-key", "sk-gemini-header");

        Optional<String> token = tokenAuthService.extractToken(request);

        assertThat(token).contains("sk-authorization");
    }

    @Test
    void validateUsesRawStoredKeyForAdminSpecificChannel() {
        TokenEntity tokenEntity = tokenEntity();
        UserEntity userEntity = userEntity(AuthConstants.ROLE_ADMIN_USER);
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));
        when(tokenKeyCodec.decode("cipher")).thenReturn("abc123");

        tokenEntity.setAllowIps("10.0.0.0/24");

        ValidatedToken validatedToken = tokenAuthService.validate("sk-abc123-88", false, "10.0.0.8");

        assertThat(validatedToken.getSpecificChannelId()).isEqualTo(88);
        assertThat(validatedToken.getRawKey()).isEqualTo("abc123");
        verify(tokenHashService).hashNormalizedKey("abc123");
        verify(tokenIpRestrictionPolicy).validate("10.0.0.0/24", "10.0.0.8");
        verify(tokenGroupRestrictionPolicy).validate(tokenEntity.getTokenGroup(), userEntity.getUserGroup());
    }

    @Test
    void validateRejectsSpecificChannelForCommonUser() {
        TokenEntity tokenEntity = tokenEntity();
        UserEntity userEntity = userEntity(AuthConstants.ROLE_COMMON_USER);
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123-88", false, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Specific channel is only allowed for admin token users");
    }

    @Test
    void validateRejectsInvalidSpecificChannelId() {
        TokenEntity tokenEntity = tokenEntity();
        UserEntity userEntity = userEntity(AuthConstants.ROLE_ADMIN_USER);
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123-not-number", false, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Specific channel id is invalid");
    }

    @Test
    void validateRejectsRetainedTokenWhenOwnerIsSoftDeleted() {
        TokenEntity tokenEntity = tokenEntity();
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        // UserRepository 只返回未软删除用户，因此保留的 Token 不能继续鉴权。
        when(userRepository.findById(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123", false, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token owner not found");
    }

    @Test
    void validateReadOnlyTokenSkipsIpRestriction() {
        TokenEntity tokenEntity = tokenEntity();
        tokenEntity.setAllowIps("10.0.0.0/24");
        UserEntity userEntity = userEntity(AuthConstants.ROLE_COMMON_USER);
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));
        when(tokenKeyCodec.decode("cipher")).thenReturn("abc123");

        tokenAuthService.validate("sk-abc123", true, "192.168.1.10");

        verify(tokenIpRestrictionPolicy, never()).validate("10.0.0.0/24", "192.168.1.10");
        verify(tokenGroupRestrictionPolicy, never()).validate(tokenEntity.getTokenGroup(), userEntity.getUserGroup());
    }

    @Test
    void validatePersistsExpiredStatusBeforeRejectingToken() {
        TokenEntity tokenEntity = tokenEntity();
        tokenEntity.setExpiredTime(Instant.now().getEpochSecond() - 1);
        stubTokenOwner(tokenEntity);
        when(tokenRepository.updateStatus(10, TokenConstants.STATUS_EXPIRED)).thenReturn(true);

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123", false, "127.0.0.1"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.TOKEN_INVALID);

        verify(tokenRepository).updateStatus(10, TokenConstants.STATUS_EXPIRED);
    }

    @Test
    void validatePersistsExhaustedStatusBeforeRejectingToken() {
        TokenEntity tokenEntity = tokenEntity();
        tokenEntity.setRemainQuota(0);
        stubTokenOwner(tokenEntity);
        when(tokenRepository.updateStatus(10, TokenConstants.STATUS_EXHAUSTED)).thenReturn(true);

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123", false, "127.0.0.1"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.TOKEN_INVALID);

        verify(tokenRepository).updateStatus(10, TokenConstants.STATUS_EXHAUSTED);
    }

    @Test
    void validateDoesNotRewritePersistedExpiredStatus() {
        TokenEntity tokenEntity = tokenEntity();
        tokenEntity.setStatus(TokenConstants.STATUS_EXPIRED);
        stubTokenOwner(tokenEntity);

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123", false, "127.0.0.1"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.TOKEN_INVALID);

        verify(tokenRepository, never()).updateStatus(10, TokenConstants.STATUS_EXPIRED);
    }

    @Test
    void validateDoesNotRewritePersistedExhaustedStatus() {
        TokenEntity tokenEntity = tokenEntity();
        tokenEntity.setStatus(TokenConstants.STATUS_EXHAUSTED);
        stubTokenOwner(tokenEntity);

        assertThatThrownBy(() -> tokenAuthService.validate("sk-abc123", false, "127.0.0.1"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.TOKEN_INVALID);

        verify(tokenRepository, never()).updateStatus(10, TokenConstants.STATUS_EXHAUSTED);
    }

    private void stubTokenOwner(TokenEntity tokenEntity) {
        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("hash");
        when(tokenRepository.findByHash("hash")).thenReturn(Optional.of(tokenEntity));
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity(AuthConstants.ROLE_COMMON_USER)));
    }

    private TokenEntity tokenEntity() {
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setId(10);
        tokenEntity.setUserId(1);
        tokenEntity.setStatus(TokenConstants.STATUS_ENABLED);
        tokenEntity.setRemainQuota(1000);
        tokenEntity.setUnlimitedQuota(false);
        tokenEntity.setKeyCiphertext("cipher");
        return tokenEntity;
    }

    private UserEntity userEntity(int role) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(1);
        userEntity.setRole(role);
        userEntity.setStatus(AuthConstants.USER_STATUS_ENABLED);
        return userEntity;
    }
}
