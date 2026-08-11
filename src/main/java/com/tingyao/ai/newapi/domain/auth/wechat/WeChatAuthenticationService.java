package com.tingyao.ai.newapi.domain.auth.wechat;

import com.tingyao.ai.newapi.domain.auth.oauth.OAuthUserCreationException;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthUserPersistenceService;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthCallbackResult;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderException;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.auth.wechat.transport.WeChatIdentityClient;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationRewardService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationSidebarService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

/** 编排微信免 state 登录及已登录用户绑定。 */
@Service
public class WeChatAuthenticationService {

    private static final String PROVIDER_NAME = "WeChat";

    private final WeChatIdentityClient identityClient;
    private final OptionService optionService;
    private final UserRepository userRepository;
    private final OAuthUserPersistenceService persistenceService;
    private final UserRegistrationSidebarService sidebarService;
    private final UserRegistrationRewardService rewardService;
    private final AuthService authService;

    public WeChatAuthenticationService(WeChatIdentityClient identityClient,
                                       OptionService optionService,
                                       UserRepository userRepository,
                                       OAuthUserPersistenceService persistenceService,
                                       UserRegistrationSidebarService sidebarService,
                                       UserRegistrationRewardService rewardService,
                                       AuthService authService) {
        this.identityClient = identityClient;
        this.optionService = optionService;
        this.userRepository = userRepository;
        this.persistenceService = persistenceService;
        this.sidebarService = sidebarService;
        this.rewardService = rewardService;
        this.authService = authService;
    }

    public OAuthCallbackResult login(String code, HttpServletRequest request) {
        if (!readBoolean("WeChatAuthEnabled", false)) {
            return failure(I18nMessageKeys.OAUTH_NOT_ENABLED, providerParameters());
        }
        try {
            String wechatId = identityClient.exchangeCode(code);
            UserEntity user = findOrCreateUser(wechatId);
            if (user == null) {
                return failure(I18nMessageKeys.USER_REGISTER_DISABLED, Map.of());
            }
            if (!Integer.valueOf(AuthConstants.USER_STATUS_ENABLED).equals(user.getStatus())) {
                return failure(I18nMessageKeys.OAUTH_USER_BANNED, Map.of());
            }
            return OAuthCallbackResult.success(authService.loginByOAuth(user, request, "wechat"));
        } catch (OAuthProviderException exception) {
            return failure(exception.getMessageKey(), exception.getParameters());
        } catch (OAuthUserCreationException exception) {
            return failure(exception.getMessageKey(), providerParameters());
        }
    }

    public OAuthCallbackResult bind(Integer userId, String code) {
        if (!readBoolean("WeChatAuthEnabled", false)) {
            return failure(I18nMessageKeys.OAUTH_NOT_ENABLED, providerParameters());
        }
        try {
            String wechatId = identityClient.exchangeCode(code);
            if (userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, wechatId).isPresent()) {
                return failure(I18nMessageKeys.OAUTH_ALREADY_BOUND, providerParameters());
            }
            if (userRepository.findById(userId).isEmpty()
                    || !userRepository.updateOAuthIdentity(userId, OAuthIdentityType.WECHAT, wechatId)) {
                return failure(I18nMessageKeys.OAUTH_USER_DELETED, Map.of());
            }
            return OAuthCallbackResult.bound();
        } catch (OAuthProviderException exception) {
            return failure(exception.getMessageKey(), exception.getParameters());
        }
    }

    private UserEntity findOrCreateUser(String wechatId) {
        Optional<UserEntity> existing = userRepository.findByOAuthIdentityIncludingDeleted(
                OAuthIdentityType.WECHAT, wechatId);
        if (existing.isPresent()) {
            UserEntity user = existing.get();
            if (user.getDeletedAt() != null) {
                throw new OAuthUserCreationException(I18nMessageKeys.OAUTH_USER_DELETED);
            }
            return user;
        }
        if (!readBoolean("RegisterEnabled", true)) {
            return null;
        }
        int nextUserId = userRepository.maxUserIdIncludingDeleted() + 1;
        RegistrationSettings settings = readRegistrationSettings();
        UserEntity user = persistenceService.createOAuthUser(
                "wechat_" + nextUserId,
                "WeChat User",
                "",
                OAuthIdentityType.WECHAT,
                wechatId,
                0,
                settings.getQuotaForNewUser()
        );
        sidebarService.initializeDefaultSidebar(user);
        rewardService.applyRewards(user, 0, settings);
        return user;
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

    private OAuthCallbackResult failure(String messageKey, Map<String, Object> parameters) {
        return OAuthCallbackResult.failure(messageKey, parameters, HttpStatus.OK);
    }

    private Map<String, Object> providerParameters() {
        return Map.of("Provider", PROVIDER_NAME);
    }
}
