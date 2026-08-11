package com.tingyao.ai.newapi.domain.user.admin;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.user.UserStatusPolicy;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理员物理删除用户及其认证数据。 */
@Service
public class AdminUserDeletionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminUserDeletionService.class);

    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;
    private final TwoFactorRepository twoFactorRepository;
    private final PasskeyCredentialRepository passkeyCredentialRepository;
    private final UserStatusPolicy userStatusPolicy;
    private final AuthzService authzService;

    public AdminUserDeletionService(UserRepository userRepository,
                                    TokenRepository tokenRepository,
                                    TwoFactorRepository twoFactorRepository,
                                    PasskeyCredentialRepository passkeyCredentialRepository,
                                    UserStatusPolicy userStatusPolicy,
                                    AuthzService authzService) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.twoFactorRepository = twoFactorRepository;
        this.passkeyCredentialRepository = passkeyCredentialRepository;
        this.userStatusPolicy = userStatusPolicy;
        this.authzService = authzService;
    }

    @Transactional
    public void delete(Integer targetUserId, AuthContext actor) {
        UserEntity targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new I18nBusinessException(
                        ErrorCode.NOT_FOUND, I18nMessageKeys.USER_NOT_EXISTS));
        if (actor == null || !userStatusPolicy.canManageTargetRole(actor.getRole(), targetUser.getRole())) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.USER_NO_PERMISSION_HIGHER_LEVEL);
        }

        // 认证数据必须先于用户记录删除，避免残留凭据继续生效。
        twoFactorRepository.hardDeleteConfiguration(targetUserId);
        passkeyCredentialRepository.deleteByUserId(targetUserId);
        tokenRepository.hardDeleteByUserId(targetUserId);
        userRepository.hardDelete(targetUserId);
        // Spring 扩展的管理员授权覆盖与用户记录在同一事务中清理。
        authzService.clearUserAuthorization(targetUserId);

        LOGGER.info("User hard-deleted, operatorId={}, userId={}, username={}",
                actor.getUserId(), targetUserId, targetUser.getUsername());
    }
}
