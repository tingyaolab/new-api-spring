package com.tingyao.ai.newapi.domain.setup;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationCommand;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationResult;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** 复现 Go PostSetup 的首次安装顺序和响应语义。 */
@Service
public class SetupInitializationService {

    private static final Logger log = LoggerFactory.getLogger(SetupInitializationService.class);
    private static final int ROOT_QUOTA = 100000000;
    private static final int USERNAME_MAX_BYTES = 12;
    private static final int PASSWORD_MIN_BYTES = 8;

    private final SetupStateService setupStateService;
    private final UserRepository userRepository;
    private final OptionService optionService;
    private final PasswordEncoder passwordEncoder;

    public SetupInitializationService(SetupStateService setupStateService,
                                      UserRepository userRepository,
                                      OptionService optionService,
                                      PasswordEncoder passwordEncoder) {
        this.setupStateService = setupStateService;
        this.userRepository = userRepository;
        this.optionService = optionService;
        this.passwordEncoder = passwordEncoder;
    }

    public SetupInitializationResult initialize(SetupInitializationCommand command) {
        if (command == null) {
            return SetupInitializationResult.failure("请求参数有误");
        }

        SetupStateSnapshot snapshot = setupStateService.refreshSnapshot();
        if (snapshot.isInitialized()) {
            return SetupInitializationResult.failure("系统已经初始化完成");
        }

        if (!snapshot.isRootUserExists()) {
            SetupInitializationResult validationResult = validateRootUser(command);
            if (validationResult != null) {
                return validationResult;
            }
            SetupInitializationResult creationResult = createRootUser(command);
            if (creationResult != null) {
                return creationResult;
            }
        }

        // Go 依次更新两个运行模式，前一项成功后不会因后一项失败而回滚。
        SetupInitializationResult optionResult = saveOperationModes(command);
        if (optionResult != null) {
            return optionResult;
        }

        try {
            setupStateService.createSetupRecord();
            setupStateService.refreshSnapshot();
            log.info("System setup completed, rootUserCreated={}", !snapshot.isRootUserExists());
            return SetupInitializationResult.success();
        } catch (RuntimeException exception) {
            return failure("系统初始化失败", exception);
        }
    }

    private SetupInitializationResult validateRootUser(SetupInitializationCommand command) {
        String username = stringOrEmpty(command.getUsername());
        if (utf8Length(username) > USERNAME_MAX_BYTES) {
            return SetupInitializationResult.failure("用户名长度不能超过12个字符");
        }

        String password = stringOrEmpty(command.getPassword());
        if (!password.equals(stringOrEmpty(command.getConfirmPassword()))) {
            return SetupInitializationResult.failure("两次输入的密码不一致");
        }
        if (utf8Length(password) < PASSWORD_MIN_BYTES) {
            return SetupInitializationResult.failure("密码长度至少为8个字符");
        }
        return null;
    }

    private SetupInitializationResult createRootUser(SetupInitializationCommand command) {
        if (!userRepository.isPersistenceAvailable()) {
            return SetupInitializationResult.failure("创建管理员账号失败: persistence is unavailable");
        }

        try {
            UserEntity rootUser = new UserEntity();
            rootUser.setUsername(stringOrEmpty(command.getUsername()));
            rootUser.setPassword(passwordEncoder.encode(stringOrEmpty(command.getPassword())));
            rootUser.setDisplayName("Root User");
            rootUser.setRole(AuthConstants.ROLE_ROOT_USER);
            rootUser.setStatus(AuthConstants.USER_STATUS_ENABLED);
            rootUser.setQuota(ROOT_QUOTA);
            rootUser.setUsedQuota(0);
            rootUser.setRequestCount(0);
            rootUser.setUserGroup("default");
            rootUser.setAffCode("");
            rootUser.setAffCount(0);
            rootUser.setAffQuota(0);
            rootUser.setAffHistory(0);
            rootUser.setInviterId(0);
            rootUser.setSetting("");
            rootUser.setLastLoginAt(0L);
            rootUser.setCreatedAt(Instant.now().getEpochSecond());
            userRepository.insert(rootUser);
            return null;
        } catch (RuntimeException exception) {
            return failure("创建管理员账号失败", exception);
        }
    }

    private SetupInitializationResult saveOperationModes(SetupInitializationCommand command) {
        try {
            optionService.updateValue("SelfUseModeEnabled", Boolean.toString(command.isSelfUseModeEnabled()));
        } catch (RuntimeException exception) {
            return failure("保存自用模式设置失败", exception);
        }

        try {
            optionService.updateValue("DemoSiteEnabled", Boolean.toString(command.isDemoSiteEnabled()));
            return null;
        } catch (RuntimeException exception) {
            return failure("保存演示站点模式设置失败", exception);
        }
    }

    private SetupInitializationResult failure(String prefix, RuntimeException exception) {
        log.warn("System setup failed, stage={}, exceptionType={}",
                prefix, exception.getClass().getSimpleName());
        String detail = exception.getMessage();
        return SetupInitializationResult.failure(detail == null || detail.isBlank()
                ? prefix
                : prefix + ": " + detail);
    }

    private String stringOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private int utf8Length(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }
}
