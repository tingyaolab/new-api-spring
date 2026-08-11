package com.tingyao.ai.newapi.domain.auth.oauth;

import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthCallbackResult;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProvider;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderException;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderRegistry;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthUserInfo;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationRewardService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationSidebarService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class OAuthCallbackService {

    private static final int USERNAME_MAX_LENGTH = 20;

    private final OAuthProviderRegistry providerRegistry;
    private final UserSessionService sessionService;
    private final UserRepository userRepository;
    private final OAuthUserPersistenceService persistenceService;
    private final UserRegistrationSidebarService sidebarService;
    private final UserRegistrationRewardService rewardService;
    private final OptionService optionService;
    private final AuthService authService;

    public OAuthCallbackService(OAuthProviderRegistry providerRegistry,
                                UserSessionService sessionService,
                                UserRepository userRepository,
                                OAuthUserPersistenceService persistenceService,
                                UserRegistrationSidebarService sidebarService,
                                UserRegistrationRewardService rewardService,
                                OptionService optionService,
                                AuthService authService) {
        this.providerRegistry = providerRegistry;
        this.sessionService = sessionService;
        this.userRepository = userRepository;
        this.persistenceService = persistenceService;
        this.sidebarService = sidebarService;
        this.rewardService = rewardService;
        this.optionService = optionService;
        this.authService = authService;
    }

    public OAuthCallbackResult handle(String providerSlug,
                                      String code,
                                      String state,
                                      String providerError,
                                      String errorDescription,
                                      HttpServletRequest request) {
        Optional<OAuthProvider> providerOptional = providerRegistry.find(providerSlug);
        if (providerOptional.isEmpty()) {
            return failure(I18nMessageKeys.OAUTH_UNKNOWN_PROVIDER, Map.of(), HttpStatus.BAD_REQUEST);
        }
        OAuthProvider provider = providerOptional.get();
        if (state == null || state.isEmpty()
                || sessionService.readOAuthState(request).filter(state::equals).isEmpty()) {
            return failure(I18nMessageKeys.OAUTH_STATE_INVALID, Map.of(), HttpStatus.FORBIDDEN);
        }
        if (!provider.isEnabled()) {
            return failure(I18nMessageKeys.OAUTH_NOT_ENABLED, providerParameters(provider), HttpStatus.OK);
        }
        // Go switches to bind mode solely from the presence of session["username"].
        boolean binding = sessionService.readUsername(request).isPresent();
        if (!binding && providerError != null && !providerError.isEmpty()) {
            return OAuthCallbackResult.directFailure(errorDescription == null ? "" : errorDescription);
        }
        try {
            OAuthUserInfo oauthUser = provider.authorize(code, resolveRedirectUri(provider, request));
            return binding
                    ? bind(provider, oauthUser, request)
                    : login(provider, oauthUser, request);
        } catch (OAuthProviderException exception) {
            return failure(exception.getMessageKey(), exception.getParameters(), HttpStatus.OK);
        } catch (OAuthUserCreationException exception) {
            return failure(exception.getMessageKey(), providerParameters(provider), HttpStatus.OK);
        }
    }

    private OAuthCallbackResult bind(OAuthProvider provider,
                                     OAuthUserInfo oauthUser,
                                     HttpServletRequest request) {
        if (isOAuthIdentityTaken(provider.identityType(), oauthUser.providerUserId())
                || isOAuthIdentityTaken(provider.identityType(), oauthUser.legacyId())) {
            return failure(I18nMessageKeys.OAUTH_ALREADY_BOUND, providerParameters(provider), HttpStatus.OK);
        }
        Integer userId = sessionService.readUserId(request).orElse(null);
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return failure(I18nMessageKeys.OAUTH_USER_DELETED, Map.of(), HttpStatus.OK);
        }
        if (!userRepository.updateOAuthIdentity(user.getId(), provider.identityType(), oauthUser.providerUserId())) {
            return failure(I18nMessageKeys.OAUTH_USER_DELETED, Map.of(), HttpStatus.OK);
        }
        return OAuthCallbackResult.bound();
    }

    private OAuthCallbackResult login(OAuthProvider provider,
                                      OAuthUserInfo oauthUser,
                                      HttpServletRequest request) {
        Optional<UserEntity> existing = findOAuthUser(provider.identityType(), oauthUser.providerUserId());
        if (existing.isEmpty() && !oauthUser.legacyId().isEmpty()) {
            existing = findOAuthUser(provider.identityType(), oauthUser.legacyId());
            existing.ifPresent(user -> userRepository.updateOAuthIdentity(
                    user.getId(), provider.identityType(), oauthUser.providerUserId()));
        }
        UserEntity user;
        if (existing.isPresent()) {
            user = existing.get();
        } else if (isOAuthIdentityTaken(provider.identityType(), oauthUser.providerUserId())) {
            return failure(I18nMessageKeys.OAUTH_USER_DELETED, Map.of(), HttpStatus.OK);
        } else {
            if (!readBoolean("RegisterEnabled", true)) {
                return failure(I18nMessageKeys.USER_REGISTER_DISABLED, Map.of(), HttpStatus.OK);
            }
            String email = normalizeEmail(oauthUser.email());
            if (!email.isEmpty() && userRepository.existsByEmailIncludingDeleted(email)) {
                return failure(I18nMessageKeys.USER_EMAIL_ALREADY_TAKEN, Map.of(), HttpStatus.OK);
            }
            user = createUser(provider, oauthUser, email, request);
        }
        if (!Integer.valueOf(AuthConstants.USER_STATUS_ENABLED).equals(user.getStatus())) {
            return failure(I18nMessageKeys.OAUTH_USER_BANNED, Map.of(), HttpStatus.OK);
        }
        return OAuthCallbackResult.success(authService.loginByOAuth(user, request, provider.slug()));
    }

    private UserEntity createUser(OAuthProvider provider,
                                  OAuthUserInfo oauthUser,
                                  String email,
                                  HttpServletRequest request) {
        String username = provider.usernamePrefix() + (userRepository.maxUserIdIncludingDeleted() + 1);
        if (oauthUser.username() != null
                && !oauthUser.username().isEmpty()
                && oauthUser.username().length() <= USERNAME_MAX_LENGTH
                && !userRepository.existsByUsernameOrEmailIncludingDeleted(oauthUser.username(), "")) {
            username = oauthUser.username();
        }
        String displayName = firstNonEmpty(oauthUser.displayName(), oauthUser.username(), provider.displayName() + " User");
        int inviterId = sessionService.readAffiliateCode(request)
                .flatMap(userRepository::findByAffiliateCode)
                .map(UserEntity::getId)
                .orElse(0);
        RegistrationSettings settings = readRegistrationSettings();
        UserEntity user = persistenceService.createOAuthUser(
                username, displayName, email, provider.identityType(), oauthUser.providerUserId(),
                inviterId, settings.getQuotaForNewUser());
        sidebarService.initializeDefaultSidebar(user);
        rewardService.applyRewards(user, inviterId, settings);
        return user;
    }

    private Optional<UserEntity> findOAuthUser(OAuthIdentityType identityType, String identity) {
        if (identity == null || identity.isEmpty()) {
            return Optional.empty();
        }
        return userRepository.findByOAuthIdentityIncludingDeleted(identityType, identity)
                .filter(user -> user.getDeletedAt() == null);
    }

    private boolean isOAuthIdentityTaken(OAuthIdentityType identityType, String identity) {
        return identity != null && !identity.isEmpty()
                && userRepository.findByOAuthIdentityIncludingDeleted(identityType, identity).isPresent();
    }

    /** LinuxDO 会校验 token 请求中的 redirect_uri，必须与公开回调页保持一致。 */
    private URI resolveRedirectUri(OAuthProvider provider, HttpServletRequest request) {
        String configuredAddress = optionService.getValue("ServerAddress").orElse("").trim();
        if (!configuredAddress.isEmpty()) {
            try {
                return new URI(stripTrailingSlash(configuredAddress) + "/oauth/" + provider.slug());
            } catch (URISyntaxException ignored) {
                // 配置异常时回退到当前请求来源，避免把错误地址发送给上游。
            }
        }
        String scheme = firstNonEmpty(request.getScheme(), "http");
        String host = firstNonEmpty(request.getServerName(), "localhost");
        int port = request.getServerPort();
        boolean defaultPort = port <= 0 || ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        String origin = scheme + "://" + host + (defaultPort ? "" : ":" + port);
        return URI.create(origin + "/oauth/" + provider.slug());
    }

    private String stripTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private RegistrationSettings readRegistrationSettings() {
        return new RegistrationSettings(
                readBoolean("RegisterEnabled", true),
                readBoolean("PasswordRegisterEnabled", true),
                readBoolean("EmailVerificationEnabled", false),
                readInt("QuotaForNewUser"),
                readInt("QuotaForInviter"),
                readInt("QuotaForInvitee"),
                readBoolean("DefaultUseAutoGroup", false)
        );
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return optionService.getValue(key)
                .map(value -> "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim()))
                .orElse(defaultValue);
    }

    private int readInt(String key) {
        try {
            return Integer.parseInt(optionService.getValue(key).orElse("0").trim());
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private String normalizeEmail(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private Map<String, Object> providerParameters(OAuthProvider provider) {
        return Map.of("Provider", provider.displayName());
    }

    private OAuthCallbackResult failure(String key, Map<String, Object> parameters, HttpStatus status) {
        return OAuthCallbackResult.failure(key, parameters, status);
    }
}
