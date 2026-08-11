package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.log.audit.UserSecurityAuditService;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonySession;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyOperationResult;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeySettings;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationSessionService;
import com.tingyao.ai.newapi.domain.security.verification.VerificationSessionState;
import com.tingyao.ai.newapi.domain.user.UserStatusPolicy;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import com.webauthn4j.data.AuthenticationData;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Optional;

/** 编排 Go Passkey 的注册、可发现登录、敏感操作验证及解绑流程。 */
@Service
public class PasskeyService {

    private static final Logger log = LoggerFactory.getLogger(PasskeyService.class);

    private final PasskeySettingsResolver settingsResolver;
    private final PasskeyWebAuthnService webAuthnService;
    private final PasskeyCredentialConverter credentialConverter;
    private final PasskeyCredentialRepository passkeyCredentialRepository;
    private final TwoFactorRepository twoFactorRepository;
    private final UserRepository userRepository;
    private final UserSessionService userSessionService;
    private final SecureVerificationSessionService secureVerificationSessionService;
    private final UserStatusPolicy userStatusPolicy;
    private final AuthService authService;
    private final UserSecurityAuditService userSecurityAuditService;

    public PasskeyService(PasskeySettingsResolver settingsResolver,
                          PasskeyWebAuthnService webAuthnService,
                          PasskeyCredentialConverter credentialConverter,
                          PasskeyCredentialRepository passkeyCredentialRepository,
                          TwoFactorRepository twoFactorRepository,
                          UserRepository userRepository,
                          UserSessionService userSessionService,
                          SecureVerificationSessionService secureVerificationSessionService,
                          UserStatusPolicy userStatusPolicy,
                          AuthService authService,
                          UserSecurityAuditService userSecurityAuditService) {
        this.settingsResolver = settingsResolver;
        this.webAuthnService = webAuthnService;
        this.credentialConverter = credentialConverter;
        this.passkeyCredentialRepository = passkeyCredentialRepository;
        this.twoFactorRepository = twoFactorRepository;
        this.userRepository = userRepository;
        this.userSessionService = userSessionService;
        this.secureVerificationSessionService = secureVerificationSessionService;
        this.userStatusPolicy = userStatusPolicy;
        this.authService = authService;
        this.userSecurityAuditService = userSecurityAuditService;
    }

    public PasskeyOperationResult<JsonNode> beginRegistration(HttpServletRequest request) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return PasskeyOperationResult.failure(unavailable.getMessage());
        }
        UserEntity user = requireSessionUser(request);
        String verificationMessage = requireRegistrationVerification(request, user.getId());
        if (verificationMessage != null) {
            return PasskeyOperationResult.failure(verificationMessage);
        }
        PasskeySettings settings = settingsResolver.resolve(request);
        JsonNode options = webAuthnService.beginRegistration(request, settings, user,
                passkeyCredentialRepository.findByUserId(user.getId()).orElse(null));
        return PasskeyOperationResult.success(options);
    }

    public PasskeyOperationResult<Void> finishRegistration(HttpServletRequest request, JsonNode payload) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return unavailable;
        }
        UserEntity user = requireSessionUser(request);
        String verificationMessage = requireRegistrationVerification(request, user.getId());
        if (verificationMessage != null) {
            return PasskeyOperationResult.failure(verificationMessage);
        }
        PasskeyCredentialEntity credential = webAuthnService.finishRegistration(
                request,
                settingsResolver.resolve(request),
                user,
                payload
        );
        passkeyCredentialRepository.replace(credential);
        userSecurityAuditService.recordPasskeyRegistration(user, request);
        log.info("Passkey registration completed, userId={}", user.getId());
        return PasskeyOperationResult.success("Passkey 注册成功", null);
    }

    public PasskeyOperationResult<JsonNode> beginLogin(HttpServletRequest request) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return PasskeyOperationResult.failure(unavailable.getMessage());
        }
        JsonNode options = webAuthnService.beginDiscoverableLogin(request, settingsResolver.resolve(request));
        return PasskeyOperationResult.success(options);
    }

    public PasskeyOperationResult<CurrentUserView> finishLogin(HttpServletRequest request, JsonNode payload) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return PasskeyOperationResult.failure(unavailable.getMessage());
        }
        PasskeyCeremonySession ceremonySession = webAuthnService.consumeLoginSession(request);
        AuthenticationData authenticationData = webAuthnService.parseAuthentication(payload);
        PasskeyCredentialEntity credential = passkeyCredentialRepository
                .findByCredentialId(credentialConverter.encodeBase64(authenticationData.getCredentialId()))
                .orElse(null);
        if (credential == null) {
            return PasskeyOperationResult.failure("未找到 Passkey 凭证");
        }
        UserEntity user = userRepository.findById(credential.getUserId()).orElse(null);
        if (user == null) {
            return PasskeyOperationResult.failure("用户信息获取失败");
        }
        if (user.getStatus() == null || user.getStatus() != AuthConstants.USER_STATUS_ENABLED) {
            return PasskeyOperationResult.failure("该用户已被禁用");
        }
        String userHandleMessage = validateUserHandle(authenticationData, user.getId());
        if (userHandleMessage != null) {
            return PasskeyOperationResult.failure(userHandleMessage);
        }
        AuthenticationData verifiedAuthentication = webAuthnService.verifyLoginAssertion(
                settingsResolver.resolve(request), ceremonySession, credential, authenticationData);
        credentialConverter.applyAuthenticationResult(credential, verifiedAuthentication);
        credential.setLastUsedAt(LocalDateTime.now());
        // Go 登录会将验证后的完整凭据通过 Upsert 重新保存。
        passkeyCredentialRepository.replace(credential);
        CurrentUserView currentUser = authService.loginByPasskey(user, request);
        return PasskeyOperationResult.success(currentUser);
    }

    public PasskeyOperationResult<JsonNode> beginVerification(HttpServletRequest request) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return PasskeyOperationResult.failure(unavailable.getMessage());
        }
        UserEntity user = requireSessionUser(request);
        PasskeyCredentialEntity credential = passkeyCredentialRepository.findByUserId(user.getId()).orElse(null);
        if (credential == null) {
            return PasskeyOperationResult.failure("该用户尚未绑定 Passkey");
        }
        JsonNode options = webAuthnService.beginVerification(request, settingsResolver.resolve(request), user, credential);
        return PasskeyOperationResult.success(options);
    }

    public PasskeyOperationResult<Void> finishVerification(HttpServletRequest request, JsonNode payload) {
        PasskeyOperationResult<Void> unavailable = disabledResult();
        if (unavailable != null) {
            return unavailable;
        }
        UserEntity user = requireSessionUser(request);
        PasskeyCredentialEntity credential = passkeyCredentialRepository.findByUserId(user.getId()).orElse(null);
        if (credential == null) {
            return PasskeyOperationResult.failure("该用户尚未绑定 Passkey");
        }
        webAuthnService.finishVerification(
                request, settingsResolver.resolve(request), user, credential, payload);
        passkeyCredentialRepository.touchLastUsed(credential.getId());
        secureVerificationSessionService.markPasskeyReady(request);
        log.info("Passkey secure verification completed, userId={}", user.getId());
        return PasskeyOperationResult.success("Passkey 验证成功", null);
    }

    public PasskeyOperationResult<Void> deletePasskey(HttpServletRequest request) {
        UserEntity user = requireSessionUser(request);
        boolean twoFactorEnabled = isTwoFactorEnabled(user.getId());
        if (!twoFactorEnabled && passkeyCredentialRepository.findByUserId(user.getId()).isEmpty()) {
            return PasskeyOperationResult.failure("该用户尚未绑定 Passkey");
        }
        String requiredMethod = twoFactorEnabled ? "2fa" : "passkey";
        String verificationMessage = requireVerifiedMethod(request, requiredMethod);
        if (verificationMessage != null) {
            return PasskeyOperationResult.failure(verificationMessage);
        }
        passkeyCredentialRepository.deleteByUserId(user.getId());
        userSecurityAuditService.recordPasskeyDeletion(user, request);
        log.info("Passkey deleted, userId={}", user.getId());
        return PasskeyOperationResult.success("Passkey 已解绑", null);
    }

    public PasskeyOperationResult<Void> resetPasskey(Integer targetUserId, AuthContext actor) {
        UserEntity targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "User not found"));
        userStatusPolicy.ensureCanManageTargetRole(actor.getRole(), targetUser.getRole());
        if (passkeyCredentialRepository.findByUserId(targetUserId).isEmpty()) {
            return PasskeyOperationResult.failure("该用户尚未绑定 Passkey");
        }
        passkeyCredentialRepository.deleteByUserId(targetUserId);
        log.info("Passkey reset by administrator, operatorId={}, userId={}", actor.getUserId(), targetUserId);
        return PasskeyOperationResult.success("Passkey 已重置", null);
    }

    private UserEntity requireSessionUser(HttpServletRequest request) {
        Integer userId = userSessionService.readUserId(request)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "未登录"));
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "获取用户信息失败"));
        if (user.getStatus() == null || user.getStatus() != AuthConstants.USER_STATUS_ENABLED) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "该用户已被禁用");
        }
        return user;
    }

    private String requireRegistrationVerification(HttpServletRequest request, Integer userId) {
        return isTwoFactorEnabled(userId) ? requireVerifiedMethod(request, "2fa") : null;
    }

    private String requireVerifiedMethod(HttpServletRequest request, String requiredMethod) {
        VerificationSessionState state = secureVerificationSessionService.readState(request);
        if (state != VerificationSessionState.VERIFIED) {
            return "请先完成安全验证";
        }
        return secureVerificationSessionService.hasVerifiedMethod(request, requiredMethod)
                ? null : "请先完成对应的安全验证";
    }

    private boolean isTwoFactorEnabled(Integer userId) {
        Optional<TwoFactorEntity> twoFactor = twoFactorRepository.findByUserId(userId);
        return twoFactor.filter(item -> Boolean.TRUE.equals(item.getIsEnabled())).isPresent();
    }

    private String validateUserHandle(AuthenticationData authenticationData, Integer expectedUserId) {
        byte[] userHandle = authenticationData.getUserHandle();
        if (userHandle == null || userHandle.length == 0) {
            return null;
        }
        try {
            int actualUserId = Integer.parseInt(new String(userHandle, StandardCharsets.UTF_8));
            return actualUserId == expectedUserId ? null : "用户句柄与凭证不匹配";
        } catch (NumberFormatException exception) {
            // Go 仅记录异常并继续兼容非数字 userHandle 的客户端。
            log.warn("Passkey login userHandle parse failed, length={}", userHandle.length);
            return null;
        }
    }

    private PasskeyOperationResult<Void> disabledResult() {
        return settingsResolver.isEnabled() ? null : PasskeyOperationResult.failure("管理员未启用 Passkey 登录");
    }
}
