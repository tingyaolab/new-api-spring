package com.tingyao.ai.newapi.domain.auth.passwordreset;

import com.tingyao.ai.newapi.domain.auth.passwordreset.model.PasswordResetResult;
import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.util.EmailAddressUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

/** 编排密码重置邮件签发与一次性密码更新。 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final VerificationCodeStore verificationCodeStore;
    private final PasswordResetMailService passwordResetMailService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public PasswordResetService(VerificationCodeStore verificationCodeStore,
                                PasswordResetMailService passwordResetMailService,
                                UserRepository userRepository,
                                PasswordEncoder passwordEncoder) {
        this.verificationCodeStore = verificationCodeStore;
        this.passwordResetMailService = passwordResetMailService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** 格式合法后隐藏邮箱存在性、查询错误和投递错误。 */
    public PasswordResetResult sendResetEmail(String rawEmail) {
        String email = EmailAddressUtils.normalize(rawEmail);
        if (!EmailAddressUtils.isFormatValid(email)) {
            return PasswordResetResult.failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }

        try {
            List<UserEntity> users = userRepository.findActiveUsersByEmail(email);
            if (users.size() == 1) {
                sendResetEmailForExistingUser(email);
            } else if (users.size() > 1) {
                log.warn("Password reset email skipped because active email is ambiguous");
            }
        } catch (RuntimeException exception) {
            log.warn("Password reset email lookup failed, reason={}", exception.getMessage());
        }
        return PasswordResetResult.success();
    }

    /** 成功更新后删除 token，失败时保留到自然过期。 */
    public PasswordResetResult resetPassword(String rawEmail, String token) {
        String email = EmailAddressUtils.normalize(rawEmail);
        if (email.isEmpty() || token == null || token.isEmpty()) {
            return PasswordResetResult.failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        if (!verificationCodeStore.isCodeValid(
                email,
                token,
                VerificationCodeStore.PASSWORD_RESET_PURPOSE)) {
            return PasswordResetResult.failure(I18nMessageKeys.USER_PASSWORD_RESET_LINK_INVALID);
        }

        try {
            List<UserEntity> users = userRepository.findActiveUsersByEmail(email);
            if (users.size() != 1) {
                return PasswordResetResult.failure(I18nMessageKeys.USER_PASSWORD_RESET_LINK_INVALID);
            }
            String password = verificationCodeStore.generateCode(12);
            String passwordHash = passwordEncoder.encode(password);
            userRepository.updatePassword(users.get(0).getId(), passwordHash);
            verificationCodeStore.delete(email, VerificationCodeStore.PASSWORD_RESET_PURPOSE);
            return PasswordResetResult.success(password);
        } catch (RuntimeException exception) {
            log.error("Password reset failed, reason={}", exception.getMessage(), exception);
            return PasswordResetResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private void sendResetEmailForExistingUser(String email) {
        String token = verificationCodeStore.generateAndRegister(
                email,
                0,
                VerificationCodeStore.PASSWORD_RESET_PURPOSE
        );
        try {
            passwordResetMailService.send(email, token);
        } catch (RuntimeException exception) {
            // Go 保留已签发 token，仅记录投递失败。
            log.error("Password reset email delivery failed, reason={}", exception.getMessage(), exception);
        }
    }
}
