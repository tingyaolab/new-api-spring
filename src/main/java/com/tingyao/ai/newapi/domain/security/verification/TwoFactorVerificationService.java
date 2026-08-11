package com.tingyao.ai.newapi.domain.security.verification;

import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorBackupCodeEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.support.security.TotpCodeValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** 统一处理 Go validateTwoFactorAuth 的 TOTP 与备用码校验。 */
@Service
public class TwoFactorVerificationService {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorVerificationService.class);
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_SECONDS = 300L;
    private static final int MAX_STATE_UPDATE_RETRIES = 5;

    private final TwoFactorRepository twoFactorRepository;
    private final TotpCodeValidator totpCodeValidator;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public TwoFactorVerificationService(TwoFactorRepository twoFactorRepository,
                                        TotpCodeValidator totpCodeValidator,
                                        PasswordEncoder passwordEncoder,
                                        Clock clock) {
        this.twoFactorRepository = twoFactorRepository;
        this.totpCodeValidator = totpCodeValidator;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /** 先尝试六位 TOTP，失败后按 Go 行为继续尝试备用码。 */
    public boolean verify(TwoFactorEntity twoFactor, String code) {
        if (twoFactor == null || !Boolean.TRUE.equals(twoFactor.getIsEnabled()) || isLocked(twoFactor)) {
            return false;
        }

        // Go 先校验 TOTP，无法通过时才把输入视作备用码。
        boolean verified = isTotpVerified(twoFactor, code) || isBackupCodeVerified(twoFactor.getUserId(), code);
        if (verified) {
            resetVerificationState(twoFactor.getId());
            return true;
        }
        advanceFailedAttempt(twoFactor);
        return false;
    }

    private boolean isTotpVerified(TwoFactorEntity twoFactor, String code) {
        if (!isSixDigitCode(code)) {
            return false;
        }
        return totpCodeValidator.isValid(twoFactor.getSecret(), code);
    }

    private boolean isBackupCodeVerified(Integer userId, String code) {
        String normalizedCode = normalizeBackupCode(code);
        if (normalizedCode == null) {
            return false;
        }
        List<TwoFactorBackupCodeEntity> backupCodes = twoFactorRepository.listUnusedBackupCodes(userId);
        for (TwoFactorBackupCodeEntity backupCode : backupCodes) {
            // 数据库条件更新负责处理多个并发请求使用同一备用码的竞争。
            if (passwordEncoder.matches(normalizedCode, backupCode.getCodeHash())) {
                return twoFactorRepository.markBackupCodeUsed(backupCode.getId(), LocalDateTime.now(clock));
            }
        }
        return false;
    }

    private void resetVerificationState(Integer twoFactorId) {
        if (!twoFactorRepository.resetVerificationState(twoFactorId, LocalDateTime.now(clock))) {
            // Go 在附带状态写入失败时只记系统日志，不推翻已通过的验证码。
            log.warn("Failed to reset two-factor verification state, twoFactorId={}", twoFactorId);
        }
    }

    private void advanceFailedAttempt(TwoFactorEntity original) {
        TwoFactorEntity current = original;
        for (int attempt = 0; attempt < MAX_STATE_UPDATE_RETRIES; attempt++) {
            LocalDateTime now = LocalDateTime.now(clock);
            if (isLocked(current, now)) {
                return;
            }
            int failedAttempts = current.getFailedAttempts() == null ? 0 : current.getFailedAttempts();
            LocalDateTime lockedUntil = failedAttempts + 1 >= MAX_FAILED_ATTEMPTS
                    ? now.plusSeconds(LOCKOUT_SECONDS)
                    : null;
            if (twoFactorRepository.advanceFailedAttempt(current, now, lockedUntil)) {
                return;
            }
            // 乐观条件未命中时重新读取，沿用 Go 的有限重试语义。
            current = twoFactorRepository.findByUserId(current.getUserId()).orElse(null);
            if (current == null) {
                return;
            }
        }
        log.warn("Failed to advance two-factor verification attempts after retries, twoFactorId={}", original.getId());
    }

    private boolean isLocked(TwoFactorEntity twoFactor) {
        return isLocked(twoFactor, LocalDateTime.now(clock));
    }

    private boolean isLocked(TwoFactorEntity twoFactor, LocalDateTime now) {
        return twoFactor != null
                && twoFactor.getLockedUntil() != null
                && now.isBefore(twoFactor.getLockedUntil());
    }

    private boolean isSixDigitCode(String code) {
        if (code == null) {
            return false;
        }
        String normalized = code.replace(" ", "");
        if (normalized.length() != 6) {
            return false;
        }
        for (int index = 0; index < normalized.length(); index++) {
            if (!Character.isDigit(normalized.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private String normalizeBackupCode(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.replace("-", "").toUpperCase(java.util.Locale.ROOT);
        if (normalized.length() != 8) {
            return null;
        }
        for (int index = 0; index < normalized.length(); index++) {
            char character = normalized.charAt(index);
            if (!((character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9'))) {
                return null;
            }
        }
        // BCrypt 比较前恢复 Go 保存时的 XXXX-XXXX 标准格式。
        return normalized.substring(0, 4) + "-" + normalized.substring(4);
    }
}
