package com.tingyao.ai.newapi.domain.auth.oauth;

import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthOperationResult;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.util.EmailAddressUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 编排 OAuth 用户的验证码邮箱绑定。 */
@Service
public class OAuthEmailBindingService {

    private static final Logger log = LoggerFactory.getLogger(OAuthEmailBindingService.class);

    private final EmailVerificationService emailVerificationService;
    private final UserRepository userRepository;

    public OAuthEmailBindingService(EmailVerificationService emailVerificationService,
                                    UserRepository userRepository) {
        this.emailVerificationService = emailVerificationService;
        this.userRepository = userRepository;
    }

    public OAuthOperationResult bind(Integer userId, String rawEmail, String code) {
        String email = EmailAddressUtils.normalize(rawEmail);
        if (!emailVerificationService.isVerificationCodeValid(email, code)) {
            return OAuthOperationResult.failure(I18nMessageKeys.USER_VERIFICATION_CODE_ERROR);
        }
        try {
            if (!userRepository.bindEmail(userId, email)) {
                return OAuthOperationResult.failure(I18nMessageKeys.USER_EMAIL_ALREADY_TAKEN);
            }
            return OAuthOperationResult.success();
        } catch (RuntimeException exception) {
            log.error("OAuth email binding failed, userId={}", userId, exception);
            return OAuthOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }
}
