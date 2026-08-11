package com.tingyao.ai.newapi.domain.security.verification;

import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.security.SecureVerificationRequest;
import com.tingyao.ai.newapi.web.dto.security.SecureVerificationView;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/** 编排 Go /api/verify 的二次验证、session 写入与系统日志。 */
@Service
public class SecureVerificationService {

    private static final Logger log = LoggerFactory.getLogger(SecureVerificationService.class);
    private static final int LOG_TYPE_SYSTEM = 4;

    private final UserRepository userRepository;
    private final TwoFactorRepository twoFactorRepository;
    private final PasskeyCredentialRepository passkeyCredentialRepository;
    private final TwoFactorVerificationService twoFactorVerificationService;
    private final SecureVerificationSessionService sessionService;
    private final LogRepository logRepository;
    private final Clock clock;

    public SecureVerificationService(UserRepository userRepository,
                                     TwoFactorRepository twoFactorRepository,
                                     PasskeyCredentialRepository passkeyCredentialRepository,
                                     TwoFactorVerificationService twoFactorVerificationService,
                                     SecureVerificationSessionService sessionService,
                                     LogRepository logRepository,
                                     Clock clock) {
        this.userRepository = userRepository;
        this.twoFactorRepository = twoFactorRepository;
        this.passkeyCredentialRepository = passkeyCredentialRepository;
        this.twoFactorVerificationService = twoFactorVerificationService;
        this.sessionService = sessionService;
        this.logRepository = logRepository;
        this.clock = clock;
    }

    /** 验证失败返回业务结果，以保持 Go 前端对 success 字段的读取方式。 */
    public SecureVerificationResult verify(Integer userId,
                                           SecureVerificationRequest request,
                                           HttpServletRequest httpServletRequest) {
        if (request == null) {
            return SecureVerificationResult.failure("参数错误");
        }
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return SecureVerificationResult.failure("获取用户信息失败");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            return SecureVerificationResult.failure("该用户已被禁用");
        }

        Optional<TwoFactorEntity> twoFactor = twoFactorRepository.findByUserId(userId);
        boolean hasTwoFactor = twoFactor.filter(item -> Boolean.TRUE.equals(item.getIsEnabled())).isPresent();
        boolean hasPasskey = passkeyCredentialRepository.findByUserId(userId).isPresent();
        if (!hasTwoFactor && !hasPasskey) {
            return SecureVerificationResult.failure("用户未启用2FA或Passkey");
        }

        String method = request.getMethod() == null ? "" : request.getMethod();
        String verificationMethod;
        boolean verified;
        // 请求方法值与 Go UniversalVerify 保持严格的小写匹配。
        if ("2fa".equals(method)) {
            if (!hasTwoFactor) {
                return SecureVerificationResult.failure("用户未启用2FA");
            }
            if (request.getCode() == null || request.getCode().isEmpty()) {
                return SecureVerificationResult.failure("验证码不能为空");
            }
            verified = twoFactorVerificationService.verify(twoFactor.get(), request.getCode());
            verificationMethod = "2FA";
        } else if ("passkey".equals(method)) {
            if (!hasPasskey) {
                return SecureVerificationResult.failure("用户未启用Passkey");
            }
            try {
                verified = sessionService.consumePasskeyReady(httpServletRequest);
            } catch (IllegalStateException exception) {
                return SecureVerificationResult.failure("Passkey 验证状态异常: " + exception.getMessage());
            }
            if (!verified) {
                return SecureVerificationResult.failure("请先完成 Passkey 验证");
            }
            verificationMethod = "Passkey";
        } else {
            return SecureVerificationResult.failure("不支持的验证方式: " + method);
        }

        if (!verified) {
            return SecureVerificationResult.failure("验证失败，请检查验证码");
        }

        // Passkey 一次性标记会在这里被清除，成功状态仅保留五分钟。
        long verifiedAt = sessionService.markVerified(httpServletRequest, method);
        recordSuccessLog(user, verificationMethod);
        log.info("Secure verification completed, userId={}, method={}", userId, verificationMethod);
        return SecureVerificationResult.success(new SecureVerificationView(
                true,
                verifiedAt + SecureVerificationSessionService.VERIFICATION_TIMEOUT_SECONDS
        ));
    }

    private void recordSuccessLog(UserEntity user, String verificationMethod) {
        // 与签到相同，安全验证成功使用系统日志类型以便用户审计查询。
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(user.getId());
        logEntity.setTokenId(0);
        logEntity.setChannelId(0);
        logEntity.setType(LOG_TYPE_SYSTEM);
        logEntity.setUsername(user.getUsername());
        logEntity.setContent("通用安全验证成功 (验证方式: " + verificationMethod + ")");
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }
}
