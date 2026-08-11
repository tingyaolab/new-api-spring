package com.tingyao.ai.newapi.domain.user.self;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 复现 Go DeleteSelf 的用户软删除语义。 */
@Service
public class UserSelfDeletionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserSelfDeletionService.class);

    private final UserRepository userRepository;
    private final Clock clock;

    public UserSelfDeletionService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public void delete(Integer userId) {
        UserEntity currentUser = loadCurrentUser(userId);
        // Go 只拒绝角色值恰好为 Root 的用户，不扩展到未知的更高角色值。
        if (Integer.valueOf(AuthConstants.ROLE_ROOT_USER).equals(currentUser.getRole())) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.USER_CANNOT_DELETE_ROOT_USER);
        }

        LocalDateTime deletedAt = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        // 自注销只写 deleted_at，不修改状态，也不级联清理认证数据。
        userRepository.softDelete(currentUser.getId(), deletedAt);
        LOGGER.info("User self-deleted, userId={}", currentUser.getId());
    }

    private UserEntity loadCurrentUser(Integer userId) {
        if (userId == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new I18nBusinessException(
                        ErrorCode.NOT_FOUND, I18nMessageKeys.USER_NOT_EXISTS));
    }
}
