package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatsView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class AdminTwoFactorService {

    private static final Logger log = LoggerFactory.getLogger(AdminTwoFactorService.class);

    private final TwoFactorRepository twoFactorRepository;
    private final UserRepository userRepository;

    public AdminTwoFactorService(TwoFactorRepository twoFactorRepository,
                                 UserRepository userRepository) {
        this.twoFactorRepository = twoFactorRepository;
        this.userRepository = userRepository;
    }

    public TwoFactorOperationResult<TwoFactorStatsView> getStats() {
        try {
            long totalUsers = userRepository.countActiveUsers();
            long enabledUsers = twoFactorRepository.countEnabledConfigurations();
            double enabledRate = totalUsers == 0 ? 0D : (double) enabledUsers / totalUsers * 100D;
            return TwoFactorOperationResult.success("", new TwoFactorStatsView(
                    totalUsers,
                    enabledUsers,
                    String.format(Locale.ROOT, "%.1f%%", enabledRate)
            ));
        } catch (RuntimeException exception) {
            log.error("Failed to query administrator two-factor statistics", exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    public TwoFactorOperationResult<Void> forceDisable(Integer targetUserId, AuthContext actor) {
        try {
            UserEntity target = userRepository.findById(targetUserId).orElse(null);
            if (target == null) {
                return TwoFactorOperationResult.failure(I18nMessageKeys.USER_NOT_EXISTS);
            }
            if (!canManage(actor, target.getRole())) {
                return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_ADMIN_ROLE_FORBIDDEN);
            }
            if (twoFactorRepository.findByUserId(targetUserId).isEmpty()) {
                return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NOT_ENABLED);
            }
            twoFactorRepository.hardDeleteConfiguration(targetUserId);
            return TwoFactorOperationResult.success(I18nMessageKeys.TWOFA_ADMIN_DISABLE_SUCCESS, null);
        } catch (RuntimeException exception) {
            log.error("Administrator failed to disable two-factor authentication, targetUserId={}",
                    targetUserId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private boolean canManage(AuthContext actor, Integer targetRole) {
        if (actor == null || actor.getRole() == null || targetRole == null) {
            return false;
        }
        return actor.getRole() == AuthConstants.ROLE_ROOT_USER || actor.getRole() > targetRole;
    }
}
