package com.tingyao.ai.newapi.domain.user.security;

import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.web.dto.user.PasskeyStatusView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatusView;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class UserSecurityStatusService {

    private final TwoFactorRepository twoFactorRepository;
    private final PasskeyCredentialRepository passkeyCredentialRepository;

    public UserSecurityStatusService(TwoFactorRepository twoFactorRepository,
                                     PasskeyCredentialRepository passkeyCredentialRepository) {
        this.twoFactorRepository = twoFactorRepository;
        this.passkeyCredentialRepository = passkeyCredentialRepository;
    }

    /** 与 Go 的 2FA 状态接口保持相同的默认字段。 */
    public TwoFactorStatusView getTwoFactorStatus(Integer userId) {
        Optional<TwoFactorEntity> twoFactor = twoFactorRepository.findByUserId(userId);
        if (twoFactor.isEmpty()) {
            return new TwoFactorStatusView(false, false, null);
        }

        TwoFactorEntity twoFactorEntity = twoFactor.get();
        boolean enabled = Boolean.TRUE.equals(twoFactorEntity.getIsEnabled());
        boolean locked = isLocked(twoFactorEntity.getLockedUntil());
        Integer backupCodesRemaining = enabled ? twoFactorRepository.countUnusedBackupCodes(userId) : null;
        return new TwoFactorStatusView(enabled, locked, backupCodesRemaining);
    }

    /** 只暴露凭证是否存在及最后使用时间，不暴露凭证材料。 */
    public PasskeyStatusView getPasskeyStatus(Integer userId) {
        Optional<PasskeyCredentialEntity> credential = passkeyCredentialRepository.findByUserId(userId);
        if (credential.isEmpty()) {
            return new PasskeyStatusView(false, null);
        }
        return new PasskeyStatusView(true, credential.get().getLastUsedAt());
    }

    /** 锁定到期后会自然恢复，无需额外写库。 */
    private boolean isLocked(LocalDateTime lockedUntil) {
        return lockedUntil != null && LocalDateTime.now().isBefore(lockedUntil);
    }
}
