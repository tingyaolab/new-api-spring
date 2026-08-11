package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.domain.log.audit.UserSecurityAuditService;
import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.domain.security.verification.TwoFactorVerificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.security.TotpCodeValidator;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorBackupCodesView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorSetupView;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 编排用户 2FA 初始化、启停和备用码轮换。 */
@Service
public class TwoFactorManagementService {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorManagementService.class);
    private static final DateTimeFormatter LOCK_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TwoFactorRepository twoFactorRepository;
    private final UserRepository userRepository;
    private final TwoFactorCredentialGenerator credentialGenerator;
    private final TwoFactorVerificationService verificationService;
    private final TotpCodeValidator totpCodeValidator;
    private final PasswordEncoder passwordEncoder;
    private final UserSecurityAuditService auditService;
    private final Clock clock;

    public TwoFactorManagementService(TwoFactorRepository twoFactorRepository,
                                      UserRepository userRepository,
                                      TwoFactorCredentialGenerator credentialGenerator,
                                      TwoFactorVerificationService verificationService,
                                      TotpCodeValidator totpCodeValidator,
                                      PasswordEncoder passwordEncoder,
                                      UserSecurityAuditService auditService,
                                      Clock clock) {
        this.twoFactorRepository = twoFactorRepository;
        this.userRepository = userRepository;
        this.credentialGenerator = credentialGenerator;
        this.verificationService = verificationService;
        this.totpCodeValidator = totpCodeValidator;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
    }

    public TwoFactorOperationResult<TwoFactorSetupView> setup(Integer userId, HttpServletRequest request) {
        try {
            return setupInternal(userId, request);
        } catch (RuntimeException exception) {
            log.error("Two-factor setup failed, userId={}", userId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private TwoFactorOperationResult<TwoFactorSetupView> setupInternal(Integer userId, HttpServletRequest request) {
        TwoFactorEntity existing = twoFactorRepository.findByUserId(userId).orElse(null);
        if (existing != null && Boolean.TRUE.equals(existing.getIsEnabled())) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_SETUP_ALREADY_ENABLED);
        }
        if (existing != null) {
            twoFactorRepository.hardDeleteConfiguration(userId);
        }

        UserEntity user = findUser(userId);
        String secret = credentialGenerator.generateSecret();
        List<String> backupCodes = credentialGenerator.generateBackupCodes();
        TwoFactorEntity twoFactor = buildDisabledTwoFactor(userId, secret);
        twoFactorRepository.insert(twoFactor);
        try {
            replaceBackupCodes(userId, backupCodes);
        } catch (RuntimeException exception) {
            // Go 保留已创建但未启用的 2FA 记录，便于再次 setup 时清理。
            log.error("Failed to save two-factor backup codes, userId={}", userId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_BACKUP_SAVE_FAILED);
        }
        auditService.recordTwoFactorSetup(user, request);
        TwoFactorSetupView view = new TwoFactorSetupView(
                secret,
                credentialGenerator.buildQrCodeData(secret, user.getUsername()),
                backupCodes
        );
        return TwoFactorOperationResult.success(I18nMessageKeys.TWOFA_SETUP_SUCCESS, view);
    }

    public TwoFactorOperationResult<Void> enable(Integer userId, String code, HttpServletRequest request) {
        try {
            return enableInternal(userId, code, request);
        } catch (RuntimeException exception) {
            log.error("Two-factor enable failed, userId={}", userId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private TwoFactorOperationResult<Void> enableInternal(Integer userId,
                                                          String code,
                                                          HttpServletRequest request) {
        TwoFactorEntity twoFactor = twoFactorRepository.findByUserId(userId).orElse(null);
        if (twoFactor == null) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_SETUP_REQUIRED);
        }
        if (Boolean.TRUE.equals(twoFactor.getIsEnabled())) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_ALREADY_ENABLED);
        }
        if (!isSixDigitCode(code)) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NUMERIC_CODE_INVALID);
        }
        if (!totpCodeValidator.isValid(twoFactor.getSecret(), code)) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_CODE_RETRY);
        }
        twoFactorRepository.enable(twoFactor.getId());
        auditService.recordTwoFactorEnabled(findUser(userId), request);
        return TwoFactorOperationResult.success(I18nMessageKeys.TWOFA_ENABLE_SUCCESS, null);
    }

    public TwoFactorOperationResult<Void> disable(Integer userId, String code, HttpServletRequest request) {
        try {
            return disableInternal(userId, code, request);
        } catch (RuntimeException exception) {
            log.error("Two-factor disable failed, userId={}", userId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private TwoFactorOperationResult<Void> disableInternal(Integer userId,
                                                           String code,
                                                           HttpServletRequest request) {
        TwoFactorEntity twoFactor = findEnabledTwoFactor(userId);
        if (twoFactor == null) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NOT_ENABLED);
        }
        TwoFactorOperationResult<Void> verificationFailure = verifyCode(twoFactor, code);
        if (verificationFailure != null) {
            return verificationFailure;
        }
        twoFactorRepository.hardDeleteConfiguration(userId);
        auditService.recordTwoFactorDisabled(findUser(userId), request);
        return TwoFactorOperationResult.success(I18nMessageKeys.TWOFA_DISABLE_SUCCESS, null);
    }

    public TwoFactorOperationResult<TwoFactorBackupCodesView> regenerateBackupCodes(
            Integer userId,
            String code,
            HttpServletRequest request) {
        try {
            return regenerateBackupCodesInternal(userId, code, request);
        } catch (RuntimeException exception) {
            log.error("Two-factor backup code regeneration failed, userId={}", userId, exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private TwoFactorOperationResult<TwoFactorBackupCodesView> regenerateBackupCodesInternal(
            Integer userId,
            String code,
            HttpServletRequest request) {
        TwoFactorEntity twoFactor = findEnabledTwoFactor(userId);
        if (twoFactor == null) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NOT_ENABLED);
        }
        if (!isSixDigitCode(code)) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NUMERIC_CODE_INVALID);
        }
        TwoFactorOperationResult<Void> verificationFailure = verifyCode(twoFactor, code);
        if (verificationFailure != null) {
            return TwoFactorOperationResult.failure(
                    verificationFailure.getMessageKey(),
                    verificationFailure.getTemplateData()
            );
        }
        List<String> backupCodes = credentialGenerator.generateBackupCodes();
        replaceBackupCodes(userId, backupCodes);
        auditService.recordTwoFactorBackupCodesRegenerated(findUser(userId), request);
        return TwoFactorOperationResult.success(
                I18nMessageKeys.TWOFA_BACKUP_REGENERATE_SUCCESS,
                new TwoFactorBackupCodesView(backupCodes)
        );
    }

    /** 登录和禁用均允许 TOTP 或备用码。 */
    public TwoFactorOperationResult<Void> verifyEnabledCode(TwoFactorEntity twoFactor, String code) {
        return verifyCode(twoFactor, code);
    }

    private TwoFactorOperationResult<Void> verifyCode(TwoFactorEntity twoFactor, String code) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (twoFactor.getLockedUntil() != null && now.isBefore(twoFactor.getLockedUntil())) {
            return lockedResult(twoFactor.getLockedUntil());
        }
        if (!isSixDigitCode(code) && !isBackupCode(code)) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_CODE_INVALID);
        }
        if (!verificationService.verify(twoFactor, code)) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_CODE_RETRY);
        }
        return null;
    }

    private TwoFactorOperationResult<Void> lockedResult(LocalDateTime lockedUntil) {
        return TwoFactorOperationResult.failure(
                I18nMessageKeys.TWOFA_LOCKED_UNTIL,
                Map.of("Until", LOCK_TIME_FORMAT.format(lockedUntil))
        );
    }

    private void replaceBackupCodes(Integer userId, List<String> backupCodes) {
        List<String> codeHashes = new ArrayList<>(backupCodes.size());
        for (String backupCode : backupCodes) {
            codeHashes.add(passwordEncoder.encode(backupCode));
        }
        twoFactorRepository.replaceBackupCodes(userId, codeHashes, LocalDateTime.now(clock));
    }

    private UserEntity findUser(Integer userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }

    private TwoFactorEntity findEnabledTwoFactor(Integer userId) {
        return twoFactorRepository.findByUserId(userId)
                .filter(item -> Boolean.TRUE.equals(item.getIsEnabled()))
                .orElse(null);
    }

    private TwoFactorEntity buildDisabledTwoFactor(Integer userId, String secret) {
        TwoFactorEntity twoFactor = new TwoFactorEntity();
        twoFactor.setUserId(userId);
        twoFactor.setSecret(secret);
        twoFactor.setIsEnabled(false);
        twoFactor.setFailedAttempts(0);
        return twoFactor;
    }

    private boolean isSixDigitCode(String code) {
        if (code == null) {
            return false;
        }
        String normalized = code.replace(" ", "");
        return normalized.length() == 6 && normalized.chars().allMatch(Character::isDigit);
    }

    private boolean isBackupCode(String code) {
        if (code == null) {
            return false;
        }
        String normalized = code.replace("-", "").toUpperCase(java.util.Locale.ROOT);
        return normalized.length() == 8
                && normalized.chars().allMatch(character -> Character.isDigit(character)
                || (character >= 'A' && character <= 'Z'));
    }
}
