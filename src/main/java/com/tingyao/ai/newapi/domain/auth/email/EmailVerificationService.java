package com.tingyao.ai.newapi.domain.auth.email;

import com.tingyao.ai.newapi.domain.auth.email.model.EmailVerificationResult;
import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.util.EmailAddressUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 编排公开邮箱验证码发送、邮箱限制和验证码校验。 */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final VerificationCodeStore codeStore;
    private final EmailVerificationMailService mailService;
    private final UserRepository userRepository;
    private final OptionService optionService;

    public EmailVerificationService(VerificationCodeStore codeStore,
                                    EmailVerificationMailService mailService,
                                    UserRepository userRepository,
                                    OptionService optionService) {
        this.codeStore = codeStore;
        this.mailService = mailService;
        this.userRepository = userRepository;
        this.optionService = optionService;
    }

    /** 发送失败返回业务结果，保持 Go 接口的 HTTP 200 兼容行为。 */
    public EmailVerificationResult sendVerificationCode(String rawEmail) {
        String email = EmailAddressUtils.normalize(rawEmail);
        if (!EmailAddressUtils.isFormatValid(email)) {
            return EmailVerificationResult.failure("Invalid parameters");
        }

        String[] emailParts = email.split("@", -1);
        if (emailParts.length != 2) {
            return EmailVerificationResult.failure("无效的邮箱地址");
        }
        String localPart = emailParts[0];
        String domainPart = emailParts[1];
        EmailVerificationResult restrictionFailure = validateEmailRestrictions(localPart, domainPart);
        if (restrictionFailure != null) {
            return restrictionFailure;
        }
        if (userRepository.existsByEmailIncludingDeleted(email)) {
            return EmailVerificationResult.failure("Email is already registered");
        }

        // Go 在 SMTP 投递前写入验证码，投递失败不会回滚内存记录。
        String code = codeStore.generateAndRegister(
                email,
                6,
                VerificationCodeStore.EMAIL_VERIFICATION_PURPOSE
        );
        try {
            mailService.send(email, code);
            return EmailVerificationResult.success();
        } catch (RuntimeException exception) {
            log.error("Email verification delivery failed, reason={}", exception.getMessage(), exception);
            return EmailVerificationResult.failure(exception.getMessage());
        }
    }

    /** 注册和邮箱绑定共用 purpose="v" 的验证码校验。 */
    public boolean isVerificationCodeValid(String rawEmail, String code) {
        String email = EmailAddressUtils.normalize(rawEmail);
        return !email.isBlank()
                && code != null
                && codeStore.isCodeValid(email, code, VerificationCodeStore.EMAIL_VERIFICATION_PURPOSE);
    }

    private EmailVerificationResult validateEmailRestrictions(String localPart, String domainPart) {
        if (readBoolean("EmailDomainRestrictionEnabled") && !isDomainAllowed(domainPart)) {
            return EmailVerificationResult.failure(
                    "The administrator has enabled the email domain name whitelist, and your email address is not allowed due to special symbols or it's not in the whitelist."
            );
        }
        if (readBoolean("EmailAliasRestrictionEnabled")
                && (localPart.contains("+") || localPart.contains("."))) {
            return EmailVerificationResult.failure("管理员已启用邮箱地址别名限制，您的邮箱地址由于包含特殊符号而被拒绝。");
        }
        return null;
    }

    private boolean isDomainAllowed(String domain) {
        String whitelist = optionService.getValue("EmailDomainWhitelist").orElse("");
        for (String configuredDomain : whitelist.split(",", -1)) {
            if (domain.equals(configuredDomain)) {
                return true;
            }
        }
        return false;
    }

    private boolean readBoolean(String key) {
        return optionService.getValue(key)
                .map(String::trim)
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(false);
    }

}
