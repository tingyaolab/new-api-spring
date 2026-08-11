package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.bootstrap.config.RegistrationProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.token.management.TokenCommandService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.auth.RegisterRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenCreateRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** 编排公开密码注册、邀请关系解析和初始令牌创建。 */
@Service
public class UserRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationService.class);
    private static final int USERNAME_MAX_LENGTH = 20;
    private static final int PASSWORD_MIN_LENGTH = 8;
    private static final int PASSWORD_MAX_LENGTH = 20;
    private static final int EMAIL_MAX_LENGTH = 50;

    private final UserRepository userRepository;
    private final OptionService optionService;
    private final UserRegistrationPersistenceService persistenceService;
    private final UserRegistrationSidebarService sidebarService;
    private final UserRegistrationRewardService rewardService;
    private final EmailVerificationService emailVerificationService;
    private final TokenCommandService tokenCommandService;
    private final RegistrationProperties registrationProperties;

    public UserRegistrationService(UserRepository userRepository,
                                   OptionService optionService,
                                   UserRegistrationPersistenceService persistenceService,
                                   UserRegistrationSidebarService sidebarService,
                                   UserRegistrationRewardService rewardService,
                                   EmailVerificationService emailVerificationService,
                                   TokenCommandService tokenCommandService,
                                   RegistrationProperties registrationProperties) {
        this.userRepository = userRepository;
        this.optionService = optionService;
        this.persistenceService = persistenceService;
        this.sidebarService = sidebarService;
        this.rewardService = rewardService;
        this.emailVerificationService = emailVerificationService;
        this.tokenCommandService = tokenCommandService;
        this.registrationProperties = registrationProperties;
    }

    /** 注册用户后执行非事务性后置效果，保持 Go Register 的提交顺序。 */
    public void register(RegisterRequest request) {
        ensurePersistenceAvailable();
        RegistrationSettings settings = readSettings();
        validateRegistrationAvailability(settings);

        String username = normalizeText(request == null ? null : request.getUsername());
        String password = request == null ? null : request.getPassword();
        String email = normalizeEmail(request == null ? null : request.getEmail());
        validateRequest(username, password, email);
        verifyEmailWhenRequired(settings, email, request == null ? null : request.getVerificationCode());

        // Go 在未开启邮箱验证时只检查用户名，不占用用户提交的邮箱。
        String emailForDuplicateCheck = settings.isEmailVerificationEnabled() ? email : "";
        if (userRepository.existsByUsernameOrEmailIncludingDeleted(username, emailForDuplicateCheck)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "User already exists");
        }

        // 无效邀请码不阻止注册，按 Go 行为退化为无邀请人。
        int inviterId = resolveInviterId(request == null ? null : request.getAffiliateCode());
        String emailForPersist = settings.isEmailVerificationEnabled() ? email : "";
        UserEntity registeredUser = persistenceService.createUser(
                username,
                password,
                emailForPersist,
                inviterId,
                settings.getQuotaForNewUser()
        );

        // Go finishInsert 先初始化边栏，再记录注册与邀请奖励。
        sidebarService.initializeDefaultSidebar(registeredUser);
        rewardService.applyRewards(registeredUser, inviterId, settings);
        createDefaultTokenWhenEnabled(registeredUser, settings);
        log.info("User registration completed, userId={}, username={}, inviterId={}",
                registeredUser.getId(), registeredUser.getUsername(), inviterId);
    }

    private RegistrationSettings readSettings() {
        // 注册配置在每次请求读取，管理员修改选项后无需重启服务。
        return new RegistrationSettings(
                readBoolean("RegisterEnabled", true),
                readBoolean("PasswordRegisterEnabled", true),
                readBoolean("EmailVerificationEnabled", false),
                readInt("QuotaForNewUser"),
                readInt("QuotaForInviter"),
                readInt("QuotaForInvitee"),
                readBoolean("DefaultUseAutoGroup", false)
        );
    }

    private void validateRegistrationAvailability(RegistrationSettings settings) {
        if (!settings.isRegisterEnabled()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "User registration is disabled");
        }
        if (!settings.isPasswordRegisterEnabled()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Password registration is disabled");
        }
    }

    private void validateRequest(String username, String password, String email) {
        if (username == null || username.length() > USERNAME_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid registration input");
        }
        if (password == null || password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid registration input");
        }
        if (email.length() > EMAIL_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid registration input");
        }
    }

    private void verifyEmailWhenRequired(RegistrationSettings settings, String email, String verificationCode) {
        if (!settings.isEmailVerificationEnabled()) {
            return;
        }
        if (email.isBlank() || verificationCode == null || verificationCode.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Email verification is required");
        }
        if (!emailVerificationService.isVerificationCodeValid(email, verificationCode)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Email verification code is invalid");
        }
        if (userRepository.existsByEmailIncludingDeleted(email)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Email is already taken");
        }
    }

    private int resolveInviterId(String affiliateCode) {
        return userRepository.findByAffiliateCode(affiliateCode)
                .map(UserEntity::getId)
                .orElse(0);
    }

    private void createDefaultTokenWhenEnabled(UserEntity registeredUser, RegistrationSettings settings) {
        if (!registrationProperties.isGenerateDefaultToken()) {
            return;
        }
        // 初始令牌字段与 Go Register 中的示例令牌保持相同默认值。
        TokenCreateRequest tokenRequest = new TokenCreateRequest();
        tokenRequest.setName(registeredUser.getUsername() + "的初始令牌");
        tokenRequest.setRemainQuota(500000);
        tokenRequest.setUnlimitedQuota(true);
        tokenRequest.setExpiredTime(-1L);
        tokenRequest.setModelLimitsEnabled(false);
        tokenRequest.setTokenGroup(settings.isDefaultUseAutoGroup() ? "auto" : "");
        tokenCommandService.createToken(registeredUser.getId(), tokenRequest);
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return optionService.getValue(key)
                .map(String::trim)
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(defaultValue);
    }

    private int readInt(String key) {
        String value = optionService.getValue(key).orElse("0");
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            // Go strconv.Atoi 对非法配置保留零值，注册不应因此中断。
            return 0;
        }
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String normalizedValue = value.trim();
        return normalizedValue.isEmpty() ? null : normalizedValue;
    }

    private String normalizeEmail(String email) {
        if (email == null) {
            return "";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void ensurePersistenceAvailable() {
        if (!userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User persistence is not available");
        }
    }
}
