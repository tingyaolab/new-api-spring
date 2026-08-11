package com.tingyao.ai.newapi.domain.user.registration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 为新注册用户写入与 Go 默认值一致的边栏模块设置。 */
@Service
public class UserRegistrationSidebarService {

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationSidebarService.class);

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public UserRegistrationSidebarService(UserRepository userRepository, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    /** 该后置初始化失败不影响已经提交的注册用户。 */
    public void initializeDefaultSidebar(UserEntity userEntity) {
        try {
            // sidebar_modules 在 Go 的 Setting JSON 中保存为嵌套 JSON 字符串。
            String sidebarModules = objectMapper.writeValueAsString(buildSidebarModules(userEntity.getRole()));
            ObjectNode settingNode = objectMapper.createObjectNode();
            settingNode.put("gotify_priority", 0);
            settingNode.put("sidebar_modules", sidebarModules);
            String setting = objectMapper.writeValueAsString(settingNode);
            userRepository.updateSetting(userEntity.getId(), setting);
            userEntity.setSetting(setting);
        } catch (Exception exception) {
            log.warn("Default sidebar initialization failed, userId={}", userEntity.getId(), exception);
        }
    }

    private Map<String, Object> buildSidebarModules(Integer role) {
        Map<String, Object> modules = new LinkedHashMap<>();
        // 普通用户默认拥有聊天、控制台和个人中心模块。
        modules.put("chat", Map.of("enabled", true, "playground", true, "chat", true));
        modules.put("console", Map.of(
                "enabled", true,
                "detail", true,
                "token", true,
                "log", true,
                "midjourney", true,
                "task", true
        ));
        modules.put("personal", Map.of("enabled", true, "topup", true, "personal", true));
        addAdminModule(modules, role);
        return modules;
    }

    private void addAdminModule(Map<String, Object> modules, Integer role) {
        if (role == null || role < AuthConstants.ROLE_ADMIN_USER) {
            return;
        }
        // 管理员可见管理模块，只有 Root 能修改系统设置。
        boolean canManageSettings = role >= AuthConstants.ROLE_ROOT_USER;
        modules.put("admin", Map.of(
                "enabled", true,
                "channel", true,
                "models", true,
                "redemption", true,
                "user", true,
                "setting", canManageSettings
        ));
    }
}
