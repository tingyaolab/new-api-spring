package com.tingyao.ai.newapi.domain.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateCodeGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.web.dto.user.UserCreateRequest;
import com.tingyao.ai.newapi.web.dto.user.UserManageRequest;
import com.tingyao.ai.newapi.web.dto.user.UserManageResultView;
import com.tingyao.ai.newapi.web.dto.user.UserUpdateRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

@Service
public class UserCommandService {

    private static final Logger log = LoggerFactory.getLogger(UserCommandService.class);

    private final UserRepository userRepository;
    private final UserStatusPolicy userStatusPolicy;
    private final PasswordEncoder passwordEncoder;
    private final AffiliateCodeGenerator affiliateCodeGenerator;
    private final OptionService optionService;
    private final AuthzService authzService;

    public UserCommandService(UserRepository userRepository,
                              UserStatusPolicy userStatusPolicy,
                              PasswordEncoder passwordEncoder,
                              AffiliateCodeGenerator affiliateCodeGenerator,
                              OptionService optionService,
                              AuthzService authzService) {
        this.userRepository = userRepository;
        this.userStatusPolicy = userStatusPolicy;
        this.passwordEncoder = passwordEncoder;
        this.affiliateCodeGenerator = affiliateCodeGenerator;
        this.optionService = optionService;
        this.authzService = authzService;
    }

    @Transactional
    public void createUser(UserCreateRequest request, AuthContext actor) {
        ensurePersistenceAvailable();

        Integer targetRole = request.getRole() == null ? AuthConstants.ROLE_COMMON_USER : request.getRole();
        userStatusPolicy.ensureCreatableRole(actor.getRole(), targetRole);

        String username = normalizeRequired(request.getUsername(), "username");
        if (userRepository.existsByUsername(username, null)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Username already exists");
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setUsername(username);
        userEntity.setPassword(passwordEncoder.encode(request.getPassword().trim()));
        userEntity.setDisplayName(resolveDisplayName(request.getDisplayName(), username));
        userEntity.setRole(targetRole);
        userEntity.setStatus(AuthConstants.USER_STATUS_ENABLED);
        userEntity.setUserGroup(resolveUserGroup());
        userEntity.setQuota(0);
        userEntity.setUsedQuota(0);
        userEntity.setRequestCount(0);
        userEntity.setAffCode(affiliateCodeGenerator.generate());
        userEntity.setAffCount(0);
        userEntity.setAffQuota(0);
        userEntity.setAffHistory(0);
        userEntity.setInviterId(0);
        userEntity.setSetting("{}");
        userEntity.setCreatedAt(Instant.now().getEpochSecond());

        userRepository.insert(userEntity);
        syncAdminPermissions(userEntity.getId(), targetRole, request.getAdminPermissions(), actor, false);
        log.info("User created, operatorId={}, userId={}, username={}", actor.getUserId(), userEntity.getId(), username);
    }

    @Transactional
    public void updateUser(UserUpdateRequest request, AuthContext actor) {
        ensurePersistenceAvailable();

        UserEntity originUser = userRepository.findByIdIncludingDeleted(request.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "User not found"));
        userStatusPolicy.ensureCanManageTargetRole(actor.getRole(), originUser.getRole());

        String username = normalizeRequired(request.getUsername(), "username");
        if (userRepository.existsByUsername(username, request.getId())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Username already exists");
        }

        if (request.getRole() != null && !request.getRole().equals(originUser.getRole())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Role update is not supported in update endpoint");
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setId(originUser.getId());
        userEntity.setUsername(username);
        userEntity.setDisplayName(resolveDisplayName(request.getDisplayName(), username));
        userEntity.setUserGroup(normalizeOptional(request.getUserGroup()));
        userEntity.setRemark(normalizeOptional(request.getRemark()));

        String password = normalizeOptional(request.getPassword());
        if (password != null) {
            userEntity.setPassword(passwordEncoder.encode(password));
        }

        userRepository.update(userEntity);
        syncAdminPermissions(originUser.getId(), originUser.getRole(), request.getAdminPermissions(), actor, true);
        log.info("User updated, operatorId={}, userId={}, username={}", actor.getUserId(), originUser.getId(), username);
    }

    @Transactional
    public UserManageResultView manageUser(UserManageRequest request, AuthContext actor) {
        ensurePersistenceAvailable();

        UserEntity userEntity = userRepository.findByIdIncludingDeleted(request.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "User not found"));
        userStatusPolicy.ensureCanManageTargetRole(actor.getRole(), userEntity.getRole());

        String action = normalizeRequired(request.getAction(), "action").toLowerCase();
        switch (action) {
            case "enable" -> updateUserStatus(userEntity, AuthConstants.USER_STATUS_ENABLED);
            case "disable" -> disableUser(userEntity);
            case "delete" -> softDeleteUser(userEntity);
            case "promote" -> promoteUser(userEntity, actor);
            case "demote" -> demoteUser(userEntity);
            case "add_quota" -> adjustQuota(userEntity, request);
            default -> throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported manage action");
        }

        log.info("User managed, operatorId={}, userId={}, action={}", actor.getUserId(), userEntity.getId(), action);
        return new UserManageResultView(userEntity.getRole(), userEntity.getStatus());
    }

    private void updateUserStatus(UserEntity userEntity, int status) {
        UserEntity updateEntity = new UserEntity();
        updateEntity.setId(userEntity.getId());
        updateEntity.setStatus(status);
        userRepository.update(updateEntity);
        userEntity.setStatus(status);
    }

    private void disableUser(UserEntity userEntity) {
        if (userEntity.getRole() != null && userEntity.getRole() >= AuthConstants.ROLE_ROOT_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Root user cannot be disabled");
        }
        updateUserStatus(userEntity, AuthConstants.USER_STATUS_DISABLED);
    }

    private void softDeleteUser(UserEntity userEntity) {
        if (userEntity.getRole() != null && userEntity.getRole() >= AuthConstants.ROLE_ROOT_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Root user cannot be deleted");
        }
        updateUserStatus(userEntity, AuthConstants.USER_STATUS_DISABLED);
        LocalDateTime deletedAt = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        userRepository.softDelete(userEntity.getId(), deletedAt);
    }

    private void promoteUser(UserEntity userEntity, AuthContext actor) {
        if (actor.getRole() == null || actor.getRole() < AuthConstants.ROLE_ROOT_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only root can promote user");
        }
        if (userEntity.getRole() != null && userEntity.getRole() >= AuthConstants.ROLE_ADMIN_USER) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "User is already admin");
        }
        UserEntity updateEntity = new UserEntity();
        updateEntity.setId(userEntity.getId());
        updateEntity.setRole(AuthConstants.ROLE_ADMIN_USER);
        userRepository.update(updateEntity);
        userEntity.setRole(AuthConstants.ROLE_ADMIN_USER);
    }

    private void demoteUser(UserEntity userEntity) {
        if (userEntity.getRole() != null && userEntity.getRole() >= AuthConstants.ROLE_ROOT_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Root user cannot be demoted");
        }
        if (userEntity.getRole() != null && userEntity.getRole() <= AuthConstants.ROLE_COMMON_USER) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "User is already common");
        }
        UserEntity updateEntity = new UserEntity();
        updateEntity.setId(userEntity.getId());
        updateEntity.setRole(AuthConstants.ROLE_COMMON_USER);
        userRepository.update(updateEntity);
        userEntity.setRole(AuthConstants.ROLE_COMMON_USER);
        authzService.clearUserAuthorization(userEntity.getId());
    }

    private void adjustQuota(UserEntity userEntity, UserManageRequest request) {
        Integer value = request.getValue();
        if (value == null || value <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota change value must be greater than zero");
        }

        String mode = normalizeRequired(request.getMode(), "mode").toLowerCase();
        int currentQuota = userEntity.getQuota() == null ? 0 : userEntity.getQuota();
        int nextQuota;
        switch (mode) {
            case "add" -> nextQuota = currentQuota + value;
            case "subtract" -> nextQuota = Math.max(0, currentQuota - value);
            case "override" -> nextQuota = value;
            default -> throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported quota mode");
        }

        UserEntity updateEntity = new UserEntity();
        updateEntity.setId(userEntity.getId());
        updateEntity.setQuota(nextQuota);
        userRepository.update(updateEntity);
    }

    private void syncAdminPermissions(Integer userId,
                                      Integer targetRole,
                                      Map<String, Map<String, Boolean>> adminPermissions,
                                      AuthContext actor,
                                      boolean clearExistingForNonAdmin) {
        if (targetRole == null || targetRole < AuthConstants.ROLE_ADMIN_USER) {
            if (clearExistingForNonAdmin && actor.getRole() != null && actor.getRole() >= AuthConstants.ROLE_ROOT_USER) {
                // 降级后清理历史管理员覆盖
                authzService.clearUserAuthorization(userId);
            }
            return;
        }
        if (adminPermissions == null || adminPermissions.isEmpty()) {
            // 省略字段表示保留现有覆盖
            return;
        }
        if (actor.getRole() == null || actor.getRole() < AuthConstants.ROLE_ROOT_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only root can update admin permissions");
        }
        authzService.setUserPermissions(userId, adminPermissions);
    }

    private String resolveUserGroup() {
        return optionService.getValue("DefaultUserGroup").orElse("default");
    }

    private String resolveDisplayName(String displayName, String username) {
        String normalizedDisplayName = normalizeOptional(displayName);
        return normalizedDisplayName == null ? username : normalizedDisplayName;
    }

    private String normalizeRequired(String value, String fieldName) {
        String normalizedValue = normalizeOptional(value);
        if (normalizedValue == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must not be blank");
        }
        return normalizedValue;
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmedValue = value.trim();
        return trimmedValue.isEmpty() ? null : trimmedValue;
    }

    private void ensurePersistenceAvailable() {
        if (!userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User persistence is not available");
        }
    }
}
