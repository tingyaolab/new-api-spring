package com.tingyao.ai.newapi.support.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import com.tingyao.ai.newapi.web.dto.auth.LoginRequest;
import com.tingyao.ai.newapi.web.dto.auth.UserSelfView;
import com.tingyao.ai.newapi.support.auth.model.PasswordLoginResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final int ACCESS_TOKEN_GENERATION_MAX_ATTEMPTS = 10;

    private final UserRepository userRepository;
    private final UserSessionService userSessionService;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenGenerator accessTokenGenerator;
    private final OptionService optionService;
    private final AuthzService authzService;
    private final ObjectMapper objectMapper;
    private final TwoFactorRepository twoFactorRepository;

    public AuthService(UserRepository userRepository,
                       UserSessionService userSessionService,
                       PasswordEncoder passwordEncoder,
                       AccessTokenGenerator accessTokenGenerator,
                       OptionService optionService,
                       AuthzService authzService,
                       ObjectMapper objectMapper,
                       TwoFactorRepository twoFactorRepository) {
        this.userRepository = userRepository;
        this.userSessionService = userSessionService;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenGenerator = accessTokenGenerator;
        this.optionService = optionService;
        this.authzService = authzService;
        this.objectMapper = objectMapper;
        this.twoFactorRepository = twoFactorRepository;
    }

    public PasswordLoginResult login(LoginRequest request, HttpServletRequest httpServletRequest) {
        ensurePersistenceAvailable();
        ensurePasswordLoginEnabled();

        String loginIdentity = normalizeText(request.getUsername());
        String password = normalizeText(request.getPassword());

        UserEntity userEntity = userRepository.findByUsernameOrEmail(loginIdentity)
                .filter(user -> isPasswordMatched(user, password))
                .filter(user -> !isUserDisabled(user))
                .orElseThrow(this::buildInvalidCredentialException);

        if (isTwoFactorEnabled(userEntity.getId())) {
            userSessionService.writePendingLoginSession(httpServletRequest, userEntity);
            return PasswordLoginResult.requireTwoFactor();
        }
        return PasswordLoginResult.completed(completeSessionLogin(userEntity, httpServletRequest, "password"));
    }

    /** Passkey 已完成 WebAuthn 签名校验后，沿用密码登录的 session 写入与登录状态更新。 */
    public CurrentUserView loginByPasskey(UserEntity userEntity, HttpServletRequest httpServletRequest) {
        ensurePersistenceAvailable();
        if (userEntity == null || isUserDisabled(userEntity)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "User is disabled");
        }
        return completeSessionLogin(userEntity, httpServletRequest, "passkey");
    }

    /** OAuth provider validation is complete; establish the same session as other login methods. */
    public CurrentUserView loginByOAuth(UserEntity userEntity,
                                        HttpServletRequest httpServletRequest,
                                        String provider) {
        ensurePersistenceAvailable();
        if (userEntity == null || isUserDisabled(userEntity)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "User is disabled");
        }
        return completeSessionLogin(userEntity, httpServletRequest, "oauth:" + provider);
    }

    /** 2FA 校验完成后才写入正式登录 Session。 */
    public CurrentUserView completeTwoFactorLogin(UserEntity userEntity, HttpServletRequest httpServletRequest) {
        return completeSessionLogin(userEntity, httpServletRequest, "2fa");
    }

    public void logout(HttpServletRequest httpServletRequest) {
        userSessionService.clearSession(httpServletRequest);
    }

    public UserSelfView getCurrentUser() {
        ensurePersistenceAvailable();
        AuthContext authContext = requireAuthContext();
        UserEntity userEntity = userRepository.findById(authContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "User not found"));
        return toUserSelfView(userEntity);
    }

    public String generateAccessToken() {
        ensurePersistenceAvailable();

        AuthContext authContext = requireAuthContext();
        UserEntity userEntity = userRepository.findById(authContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "User not found"));

        for (int attempt = 0; attempt < ACCESS_TOKEN_GENERATION_MAX_ATTEMPTS; attempt++) {
            String accessToken = accessTokenGenerator.generate();
            if (userRepository.findByAccessToken(accessToken).isPresent()) {
                continue;
            }
            userRepository.updateAccessToken(userEntity.getId(), accessToken);
            log.info("Access token issued, userId={}", userEntity.getId());
            return accessToken;
        }

        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to generate access token");
    }

    public void authenticate(HttpServletRequest request, HttpServletResponse response, int minRole) {
        ensurePersistenceAvailable();

        ResolvedCredential resolvedCredential = resolveCredential(request)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required"));

        UserEntity userEntity = resolvedCredential.userEntity();
        validateNewApiUserHeader(request, userEntity.getId());
        validateUserStatus(userEntity);
        validateUserRole(userEntity, minRole);

        response.setHeader(AuthConstants.HEADER_AUTH_VERSION, AuthConstants.AUTH_VERSION);
        AuthContextHolder.set(new AuthContext(
                userEntity.getId(),
                userEntity.getUsername(),
                userEntity.getDisplayName(),
                userEntity.getRole(),
                userEntity.getStatus(),
                userEntity.getUserGroup(),
                resolvedCredential.useAccessToken()
        ));
    }

    private Optional<ResolvedCredential> resolveCredential(HttpServletRequest request) {
        Optional<UserEntity> sessionUser = userSessionService.readUserId(request)
                .flatMap(userRepository::findById);
        if (sessionUser.isPresent()) {
            return Optional.of(new ResolvedCredential(sessionUser.get(), false));
        }

        String accessToken = extractBearerToken(request);
        if (accessToken == null) {
            return Optional.empty();
        }

        return userRepository.findByAccessToken(accessToken)
                .map(userEntity -> new ResolvedCredential(userEntity, true));
    }

    private String extractBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader(AuthConstants.HEADER_AUTHORIZATION);
        if (authorization == null || authorization.isBlank()) {
            return null;
        }

        String normalizedAuthorization = authorization.trim();
        if (!normalizedAuthorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }

        String token = normalizedAuthorization.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private void validateNewApiUserHeader(HttpServletRequest request, Integer expectedUserId) {
        String headerValue = request.getHeader(AuthConstants.HEADER_NEW_API_USER);
        if (headerValue == null || headerValue.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "New-Api-User header is required");
        }

        Integer headerUserId;
        try {
            headerUserId = Integer.parseInt(headerValue.trim());
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "New-Api-User header is invalid");
        }

        if (!headerUserId.equals(expectedUserId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "New-Api-User header does not match current user");
        }
    }

    private void validateUserStatus(UserEntity userEntity) {
        if (isUserDisabled(userEntity)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "User is disabled");
        }
    }

    private void validateUserRole(UserEntity userEntity, int minRole) {
        Integer role = userEntity.getRole();
        if (role == null || role < AuthConstants.ROLE_COMMON_USER) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "User role is invalid");
        }
        if (role < minRole) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Permission denied");
        }
    }

    private void ensurePasswordLoginEnabled() {
        String optionValue = optionService.getValue("PasswordLoginEnabled").orElse(null);
        if (optionValue == null) {
            return;
        }

        String normalizedValue = optionValue.trim();
        if ("false".equalsIgnoreCase(normalizedValue) || "0".equals(normalizedValue)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Password login is disabled");
        }
    }

    private boolean isPasswordMatched(UserEntity userEntity, String rawPassword) {
        String storedPassword = userEntity.getPassword();
        return storedPassword != null
                && rawPassword != null
                && !rawPassword.isBlank()
                && passwordEncoder.matches(rawPassword, storedPassword);
    }

    private boolean isUserDisabled(UserEntity userEntity) {
        return userEntity.getStatus() != null && userEntity.getStatus() == AuthConstants.USER_STATUS_DISABLED;
    }

    private boolean isTwoFactorEnabled(Integer userId) {
        Optional<TwoFactorEntity> twoFactor = twoFactorRepository.findByUserId(userId);
        return twoFactor.filter(item -> Boolean.TRUE.equals(item.getIsEnabled())).isPresent();
    }

    private CurrentUserView toCurrentUserView(UserEntity userEntity, boolean useAccessToken) {
        return new CurrentUserView(
                userEntity.getId(),
                userEntity.getUsername(),
                userEntity.getDisplayName(),
                userEntity.getRole(),
                userEntity.getStatus(),
                userEntity.getUserGroup(),
                useAccessToken
        );
    }

    private CurrentUserView completeSessionLogin(UserEntity userEntity,
                                                 HttpServletRequest httpServletRequest,
                                                 String method) {
        userSessionService.writeLoginSession(httpServletRequest, userEntity);
        userRepository.updateLastLoginAt(userEntity.getId(), Instant.now().getEpochSecond());
        log.info("User login succeeded, userId={}, username={}, method={}",
                userEntity.getId(), userEntity.getUsername(), method);
        return toCurrentUserView(userEntity, false);
    }

    private UserSelfView toUserSelfView(UserEntity userEntity) {
        return new UserSelfView(
                userEntity.getId(),
                userEntity.getUsername(),
                userEntity.getDisplayName(),
                userEntity.getRole(),
                userEntity.getStatus(),
                userEntity.getEmail(),
                userEntity.getGithubId(),
                userEntity.getDiscordId(),
                userEntity.getOidcId(),
                userEntity.getWechatId(),
                userEntity.getTelegramId(),
                userEntity.getLinuxDoId(),
                userEntity.getUserGroup(),
                userEntity.getQuota(),
                userEntity.getUsedQuota(),
                userEntity.getRequestCount(),
                userEntity.getAffCode(),
                userEntity.getAffCount(),
                userEntity.getAffQuota(),
                userEntity.getAffHistory(),
                userEntity.getInviterId(),
                userEntity.getSetting(),
                userEntity.getStripeCustomer(),
                extractSidebarModules(userEntity.getSetting()),
                buildUserPermissions(userEntity.getId(), userEntity.getRole())
        );
    }

    private String extractSidebarModules(String setting) {
        if (setting == null || setting.isBlank()) {
            return "";
        }
        try {
            JsonNode rootNode = objectMapper.readTree(setting);
            JsonNode sidebarModulesNode = rootNode.get("sidebar_modules");
            if (sidebarModulesNode == null || sidebarModulesNode.isNull()) {
                return "";
            }
            return objectMapper.writeValueAsString(sidebarModulesNode);
        } catch (Exception exception) {
            return "";
        }
    }

    private Map<String, Object> buildUserPermissions(Integer userId, Integer role) {
        Map<String, Object> permissions = new LinkedHashMap<>();
        int normalizedRole = role == null ? AuthConstants.ROLE_COMMON_USER : role;
        if (normalizedRole >= AuthConstants.ROLE_ROOT_USER) {
            permissions.put("sidebar_settings", false);
            permissions.put("sidebar_modules", Map.of());
        } else if (normalizedRole >= AuthConstants.ROLE_ADMIN_USER) {
            permissions.put("sidebar_settings", true);
            permissions.put("sidebar_modules", Map.of("admin", Map.of("setting", false)));
        } else {
            permissions.put("sidebar_settings", true);
            permissions.put("sidebar_modules", Map.of("admin", false));
        }
        permissions.put("admin_permissions", buildAdminPermissions(userId, normalizedRole));
        return permissions;
    }

    private Map<String, Map<String, Boolean>> buildAdminPermissions(Integer userId, int role) {
        return authzService.capabilities(userId, role);
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }

    private void ensurePersistenceAvailable() {
        if (!userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User persistence is not available");
        }
    }

    private BusinessException buildInvalidCredentialException() {
        return new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid username or password");
    }

    private String normalizeText(String text) {
        return text == null ? null : text.trim();
    }

    private static final class ResolvedCredential {

        private final UserEntity userEntity;
        private final boolean useAccessToken;

        private ResolvedCredential(UserEntity userEntity, boolean useAccessToken) {
            this.userEntity = userEntity;
            this.useAccessToken = useAccessToken;
        }

        private UserEntity userEntity() {
            return userEntity;
        }

        private boolean useAccessToken() {
            return useAccessToken;
        }
    }
}
