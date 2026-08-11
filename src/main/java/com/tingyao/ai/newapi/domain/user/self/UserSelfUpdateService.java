package com.tingyao.ai.newapi.domain.user.self;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateCommand;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateMode;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 复现 Go UpdateSelf 的字段分流和自助更新白名单。 */
@Service
public class UserSelfUpdateService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserSelfUpdateService.class);
    private static final int PROFILE_TEXT_MAX_LENGTH = 20;
    private static final int PASSWORD_MIN_LENGTH = 8;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    public UserSelfUpdateService(UserRepository userRepository,
                                 PasswordEncoder passwordEncoder,
                                 ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public UserSelfUpdateMode update(Integer userId, UserSelfUpdateCommand command) {
        if (command == null) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
        }
        UserEntity currentUser = loadCurrentUser(userId);
        // Go 按字段存在性分流，侧栏字段优先于语言字段。
        if (command.isSidebarModulesPresent()) {
            updateSetting(currentUser, "sidebar_modules", command.getSidebarModules());
            return UserSelfUpdateMode.SIDEBAR;
        }
        if (command.isLanguagePresent()) {
            updateSetting(currentUser, "language", command.getLanguage());
            return UserSelfUpdateMode.LANGUAGE;
        }
        updateProfile(currentUser, command);
        return UserSelfUpdateMode.PROFILE;
    }

    private UserEntity loadCurrentUser(Integer userId) {
        if (userId == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new I18nBusinessException(
                        ErrorCode.NOT_FOUND, I18nMessageKeys.USER_NOT_EXISTS));
    }

    private void updateSetting(UserEntity currentUser, String fieldName, String fieldValue) {
        ObjectNode settingNode = readSettingObject(currentUser);
        // Go UserSetting 的 gotify_priority 未使用 omitempty，序列化时始终存在。
        if (!settingNode.has("gotify_priority")) {
            settingNode.put("gotify_priority", 0);
        }
        // Go 对非字符串值不改目标字段，但仍按设置更新分支返回成功。
        if (fieldValue != null) {
            settingNode.put(fieldName, fieldValue);
        }
        try {
            userRepository.updateSetting(currentUser.getId(), objectMapper.writeValueAsString(settingNode));
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_UPDATE_FAILED);
        }
    }

    private ObjectNode readSettingObject(UserEntity currentUser) {
        String setting = currentUser.getSetting();
        if (setting == null || setting.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode settingNode = objectMapper.readTree(setting);
            if (settingNode instanceof ObjectNode objectNode) {
                return objectNode;
            }
        } catch (Exception exception) {
            LOGGER.warn("Failed to parse user setting, rebuilding setting JSON, userId={}", currentUser.getId());
        }
        return objectMapper.createObjectNode();
    }

    private void updateProfile(UserEntity currentUser, UserSelfUpdateCommand command) {
        validateProfile(command);
        UserEntity updateEntity = new UserEntity();
        updateEntity.setId(currentUser.getId());
        boolean changed = applyProfileFields(currentUser, command, updateEntity);
        changed = applyPassword(currentUser, command, updateEntity) || changed;
        if (!changed) {
            return;
        }
        try {
            userRepository.update(updateEntity);
        } catch (DuplicateKeyException exception) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.USER_EXISTS);
        }
    }

    private boolean applyProfileFields(UserEntity currentUser,
                                       UserSelfUpdateCommand command,
                                       UserEntity updateEntity) {
        boolean changed = false;
        String username = command.getUsername();
        if (username != null && !username.isEmpty()) {
            if (!username.equals(currentUser.getUsername())
                    && userRepository.existsByUsername(username, currentUser.getId())) {
                throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.USER_EXISTS);
            }
            updateEntity.setUsername(username);
            changed = true;
        }
        String displayName = command.getDisplayName();
        if (displayName != null && !displayName.isEmpty()) {
            updateEntity.setDisplayName(displayName);
            changed = true;
        }
        return changed;
    }

    private boolean applyPassword(UserEntity currentUser,
                                  UserSelfUpdateCommand command,
                                  UserEntity updateEntity) {
        String newPassword = command.getPassword();
        if (newPassword == null || newPassword.isEmpty()) {
            return false;
        }
        if (currentUser.getPassword() == null || currentUser.getPassword().isEmpty()) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.USER_PASSWORD_UNSET);
        }
        String originalPassword = command.getOriginalPassword() == null ? "" : command.getOriginalPassword();
        if (!passwordEncoder.matches(originalPassword, currentUser.getPassword())) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.USER_ORIGINAL_PASSWORD_ERROR);
        }
        updateEntity.setPassword(passwordEncoder.encode(newPassword));
        return true;
    }

    private void validateProfile(UserSelfUpdateCommand command) {
        if (exceedsMaxLength(command.getUsername(), PROFILE_TEXT_MAX_LENGTH)
                || exceedsMaxLength(command.getDisplayName(), PROFILE_TEXT_MAX_LENGTH)
                || hasInvalidPasswordLength(command.getPassword())) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
        }
    }

    private boolean hasInvalidPasswordLength(String password) {
        if (password == null || password.isEmpty()) {
            return false;
        }
        int passwordLength = codePointLength(password);
        return passwordLength < PASSWORD_MIN_LENGTH || passwordLength > PROFILE_TEXT_MAX_LENGTH;
    }

    private boolean exceedsMaxLength(String value, int maxLength) {
        return value != null && codePointLength(value) > maxLength;
    }

    private int codePointLength(String value) {
        return value.codePointCount(0, value.length());
    }
}
