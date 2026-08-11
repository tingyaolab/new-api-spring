package com.tingyao.ai.newapi.domain.auth.oauth;

import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateCodeGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** 在同一事务内持久化 OAuth 新用户及其身份绑定。 */
@Service
public class OAuthUserPersistenceService {

    private final UserRepository userRepository;
    private final AffiliateCodeGenerator affiliateCodeGenerator;
    private final Clock clock;

    public OAuthUserPersistenceService(UserRepository userRepository,
                                       AffiliateCodeGenerator affiliateCodeGenerator,
                                       Clock clock) {
        this.userRepository = userRepository;
        this.affiliateCodeGenerator = affiliateCodeGenerator;
        this.clock = clock;
    }

    @Transactional
    public UserEntity createOAuthUser(String username,
                                      String displayName,
                                      String email,
                                      OAuthIdentityType identityType,
                                      String identity,
                                      int inviterId,
                                      int initialQuota) {
        if (!userRepository.reserveEmailForCreate(email)) {
            throw new OAuthUserCreationException(I18nMessageKeys.USER_EMAIL_ALREADY_TAKEN);
        }
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword("");
        user.setDisplayName(displayName);
        user.setEmail(email);
        applyOAuthIdentity(user, identityType, identity);
        user.setRole(AuthConstants.ROLE_COMMON_USER);
        user.setStatus(AuthConstants.USER_STATUS_ENABLED);
        user.setQuota(initialQuota);
        user.setUsedQuota(0);
        user.setRequestCount(0);
        user.setUserGroup("default");
        user.setAffCode(affiliateCodeGenerator.generate());
        user.setAffCount(0);
        user.setAffQuota(0);
        user.setAffHistory(0);
        user.setInviterId(inviterId);
        user.setSetting("{}");
        user.setCreatedAt(Instant.now(clock).getEpochSecond());
        try {
            userRepository.insert(user);
        } catch (DuplicateKeyException exception) {
            throw new OAuthUserCreationException(I18nMessageKeys.OAUTH_ALREADY_BOUND);
        }
        return user;
    }

    private void applyOAuthIdentity(UserEntity user,
                                    OAuthIdentityType identityType,
                                    String identity) {
        switch (identityType) {
            case GITHUB -> user.setGithubId(identity);
            case DISCORD -> user.setDiscordId(identity);
            case OIDC -> user.setOidcId(identity);
            case LINUX_DO -> user.setLinuxDoId(identity);
            case WECHAT -> user.setWechatId(identity);
            case TELEGRAM -> user.setTelegramId(identity);
        }
    }
}
