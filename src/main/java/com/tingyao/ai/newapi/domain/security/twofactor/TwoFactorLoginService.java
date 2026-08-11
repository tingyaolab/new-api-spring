package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 完成 pending Session 对应的 2FA 登录。 */
@Service
public class TwoFactorLoginService {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorLoginService.class);

    private final UserSessionService userSessionService;
    private final UserRepository userRepository;
    private final TwoFactorRepository twoFactorRepository;
    private final TwoFactorManagementService managementService;
    private final AuthService authService;

    public TwoFactorLoginService(UserSessionService userSessionService,
                                 UserRepository userRepository,
                                 TwoFactorRepository twoFactorRepository,
                                 TwoFactorManagementService managementService,
                                 AuthService authService) {
        this.userSessionService = userSessionService;
        this.userRepository = userRepository;
        this.twoFactorRepository = twoFactorRepository;
        this.managementService = managementService;
        this.authService = authService;
    }

    public TwoFactorOperationResult<CurrentUserView> login(String code, HttpServletRequest request) {
        try {
            return loginInternal(code, request);
        } catch (RuntimeException exception) {
            log.error("Two-factor login failed", exception);
            return TwoFactorOperationResult.failure(I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private TwoFactorOperationResult<CurrentUserView> loginInternal(String code, HttpServletRequest request) {
        Integer pendingUserId = userSessionService.readPendingUserId(request).orElse(null);
        if (pendingUserId == null) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_LOGIN_SESSION_EXPIRED);
        }
        UserEntity user = userRepository.findById(pendingUserId).orElse(null);
        if (user == null) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.USER_NOT_EXISTS);
        }
        TwoFactorEntity twoFactor = twoFactorRepository.findByUserId(user.getId()).orElse(null);
        if (twoFactor == null || !Boolean.TRUE.equals(twoFactor.getIsEnabled())) {
            return TwoFactorOperationResult.failure(I18nMessageKeys.TWOFA_NOT_ENABLED);
        }
        TwoFactorOperationResult<Void> verificationFailure = managementService.verifyEnabledCode(twoFactor, code);
        if (verificationFailure != null) {
            return TwoFactorOperationResult.failure(
                    verificationFailure.getMessageKey(),
                    verificationFailure.getTemplateData()
            );
        }

        // Go 先清理 pending 字段，再建立正式登录态。
        userSessionService.clearPendingLoginSession(request);
        CurrentUserView currentUser = authService.completeTwoFactorLogin(user, request);
        return TwoFactorOperationResult.success("", currentUser);
    }
}
