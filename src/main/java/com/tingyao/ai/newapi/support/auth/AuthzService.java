package com.tingyao.ai.newapi.support.auth;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.AuthzRoleEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.CasbinRuleEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.repository.AuthzPolicyRepository;
import com.tingyao.ai.newapi.support.auth.policy.AuthzPermissionKey;
import com.tingyao.ai.newapi.support.auth.policy.AuthzPolicySnapshot;
import com.tingyao.ai.newapi.web.dto.authz.PermissionActionView;
import com.tingyao.ai.newapi.web.dto.authz.PermissionCatalogView;
import com.tingyao.ai.newapi.web.dto.authz.PermissionResourceView;
import com.tingyao.ai.newapi.web.dto.authz.PermissionRoleView;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AuthzService {

    private static final Logger log = LoggerFactory.getLogger(AuthzService.class);

    /** 当前 Go 权限目录仅开放 channel */
    private static final String RESOURCE_CHANNEL = "channel";

    /** 查看渠道列表与详情 */
    private static final String ACTION_READ = "read";

    /** 测试、启停、余额等操作 */
    private static final String ACTION_OPERATE = "operate";

    /** 非敏感路由配置写入 */
    private static final String ACTION_WRITE = "write";

    /** 密钥、BaseURL、覆盖规则写入 */
    private static final String ACTION_SENSITIVE_WRITE = "sensitive_write";

    /** 完整密钥查看权限 */
    private static final String ACTION_SECRET_VIEW = "secret_view";

    /** Go 内置超级角色 */
    private static final String ROLE_ROOT = "root";

    /** Go 内置管理员角色 */
    private static final String ROLE_ADMIN = "admin";

    private final AuthzPolicyRepository authzPolicyRepository;
    private final AtomicReference<AuthzPolicySnapshot> policySnapshotRef =
            new AtomicReference<>(AuthzPolicySnapshot.unavailable());

    public AuthzService(AuthzPolicyRepository authzPolicyRepository) {
        this.authzPolicyRepository = authzPolicyRepository;
    }

    @PostConstruct
    public void initialize() {
        try {
            if (!authzPolicyRepository.isPersistenceAvailable()) {
                // 权限表不可用时必须 fail-closed
                policySnapshotRef.set(AuthzPolicySnapshot.unavailable());
                return;
            }
            seedBuiltInPolicies();
            refreshPolicySnapshot();
        } catch (RuntimeException exception) {
            policySnapshotRef.set(AuthzPolicySnapshot.unavailable());
            log.error("Authz policy initialization failed", exception);
        }
    }

    public boolean can(AuthContext authContext, String permission) {
        if (authContext == null || permission == null || permission.isBlank()) {
            return false;
        }
        if (authContext.getRole() != null && authContext.getRole() >= AuthConstants.ROLE_ROOT_USER) {
            // Root 对齐 Go superuser 语义
            return true;
        }

        AuthzPermissionKey permissionKey = parsePermission(permission);
        if (permissionKey == null || authContext.getRole() == null
                || authContext.getRole() < AuthConstants.ROLE_ADMIN_USER) {
            return false;
        }

        AuthzPolicySnapshot snapshot = policySnapshotRef.get();
        if (!snapshot.isAvailable()) {
            return false;
        }
        String userSubject = userSubject(authContext.getUserId());
        String userEffect = snapshot.effect(userSubject, permissionKey);
        if (AuthzPolicySnapshot.EFFECT_DENY.equals(userEffect)) {
            // 用户级 deny 优先于角色基线
            return false;
        }
        if (AuthzPolicySnapshot.EFFECT_ALLOW.equals(userEffect)) {
            return true;
        }
        return AuthzPolicySnapshot.EFFECT_ALLOW.equals(snapshot.effect(roleSubject(ROLE_ADMIN), permissionKey));
    }

    public Map<String, Map<String, Boolean>> capabilities(Integer userId, Integer role) {
        Map<String, Map<String, Boolean>> result = new LinkedHashMap<>();
        for (PermissionResourceView resource : buildResourceCatalog()) {
            Map<String, Boolean> actions = new LinkedHashMap<>();
            for (PermissionActionView action : resource.getActions()) {
                // 前端需要完整矩阵，缺项不能留给 UI 猜
                String permission = resource.getResource() + "." + action.getAction();
                AuthContext context = new AuthContext(
                        userId,
                        "",
                        "",
                        role,
                        AuthConstants.USER_STATUS_ENABLED,
                        "",
                        false
                );
                actions.put(action.getAction(), can(context, permission));
            }
            result.put(resource.getResource(), actions);
        }
        return result;
    }

    public PermissionCatalogView getCatalog() {
        List<PermissionRoleView> roles = new ArrayList<>();
        // catalog roles 与 Go authz.Roles 对齐
        roles.add(new PermissionRoleView(ROLE_ROOT, "Root", true, true, roleGrants(ROLE_ROOT)));
        roles.add(new PermissionRoleView(ROLE_ADMIN, "Admin", true, false, roleGrants(ROLE_ADMIN)));
        return new PermissionCatalogView(buildResourceCatalog(), roles);
    }

    public Set<String> getBootstrapPermissions() {
        Set<String> permissions = new LinkedHashSet<>();
        for (PermissionResourceView resource : buildResourceCatalog()) {
            for (PermissionActionView action : resource.getActions()) {
                permissions.add(resource.getResource() + "." + action.getAction());
            }
        }
        return permissions;
    }

    @Transactional
    public void setUserPermissions(Integer userId, Map<String, Map<String, Boolean>> permissions) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "user id is required");
        }
        ensurePersistenceReady();

        for (String resource : knownResources()) {
            Map<String, Boolean> actions = permissions == null ? Map.of() : permissions.get(resource);
            // 仅保存相对 Admin baseline 不同的覆盖
            List<CasbinRuleEntity> rules = buildUserOverrideRules(userId, resource, actions);
            authzPolicyRepository.replaceUserPolicies(userSubject(userId), resource, rules);
        }
        refreshPolicySnapshot();
    }

    @Transactional
    public void clearUserAuthorization(Integer userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        ensurePersistenceReady();
        // 用户降级时移除所有覆盖
        authzPolicyRepository.clearUserPolicies(userSubject(userId));
        refreshPolicySnapshot();
    }

    public void refreshPolicySnapshot() {
        ensurePersistenceReady();
        // 每次刷新替换完整快照
        List<CasbinRuleEntity> rules = authzPolicyRepository.listRules();
        policySnapshotRef.set(AuthzPolicySnapshot.from(rules));
    }

    private void seedBuiltInPolicies() {
        long now = Instant.now().getEpochSecond();
        authzPolicyRepository.upsertRole(roleEntity(ROLE_ROOT, "Root", "Built-in root authorization role", 0, now));
        authzPolicyRepository.upsertRole(roleEntity(ROLE_ADMIN, "Admin", "Built-in admin authorization role", 10, now));

        List<CasbinRuleEntity> adminRules = new ArrayList<>();
        for (Map.Entry<String, Boolean> entry : adminBaselineActions().entrySet()) {
            if (Boolean.TRUE.equals(entry.getValue())) {
                // Root 不写显式策略，Admin 写默认 allow
                adminRules.add(policyRule(roleSubject(ROLE_ADMIN), RESOURCE_CHANNEL, entry.getKey(), AuthzPolicySnapshot.EFFECT_ALLOW));
            }
        }
        authzPolicyRepository.replaceRolePolicies(List.of(roleSubject(ROLE_ROOT), roleSubject(ROLE_ADMIN)), adminRules);
    }

    private AuthzRoleEntity roleEntity(String key, String name, String description, int sort, long now) {
        AuthzRoleEntity entity = new AuthzRoleEntity();
        entity.setKey(key);
        entity.setName(name);
        entity.setDescription(description);
        entity.setBuiltIn(true);
        entity.setEnabled(true);
        entity.setSort(sort);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return entity;
    }

    private List<CasbinRuleEntity> buildUserOverrideRules(Integer userId,
                                                          String resource,
                                                          Map<String, Boolean> actions) {
        if (actions == null || actions.isEmpty()) {
            return List.of();
        }
        List<CasbinRuleEntity> rules = new ArrayList<>();
        for (String action : knownActions(resource)) {
            Boolean desired = actions.get(action);
            if (desired == null) {
                continue;
            }
            // 缺省值仍交给 Admin baseline
            boolean baseline = adminBaselineAllows(resource, action);
            if (desired == baseline) {
                continue;
            }
            rules.add(policyRule(userSubject(userId), resource, action,
                    desired ? AuthzPolicySnapshot.EFFECT_ALLOW : AuthzPolicySnapshot.EFFECT_DENY));
        }
        return rules;
    }

    private CasbinRuleEntity policyRule(String subject, String resource, String action, String effect) {
        CasbinRuleEntity entity = new CasbinRuleEntity();
        entity.setPtype("p");
        entity.setV0(subject);
        entity.setV1(resource);
        entity.setV2(action);
        entity.setV3(effect);
        entity.setV4("");
        entity.setV5("");
        return entity;
    }

    private List<PermissionResourceView> buildResourceCatalog() {
        List<PermissionActionView> channelActions = new ArrayList<>();
        // label_key 与 Go 目前直接给英文文案
        channelActions.add(new PermissionActionView(ACTION_READ, "Read channels", "View channel lists and details without secrets."));
        channelActions.add(new PermissionActionView(ACTION_OPERATE, "Operate channels", "Test channels, refresh balances, and enable/disable channels."));
        channelActions.add(new PermissionActionView(ACTION_WRITE, "Edit channel routing", "Edit non-sensitive settings such as models, groups, and routing rules."));
        channelActions.add(new PermissionActionView(ACTION_SENSITIVE_WRITE, "Edit sensitive channel settings", "Create channels or edit keys, base URLs, and overrides."));
        channelActions.add(new PermissionActionView(ACTION_SECRET_VIEW, "View channel secrets", "Reserved for viewing complete channel keys after secure verification."));
        return List.of(new PermissionResourceView(RESOURCE_CHANNEL, "Channel Management", channelActions));
    }

    private Map<String, Map<String, Boolean>> roleGrants(String roleKey) {
        Map<String, Map<String, Boolean>> grants = new LinkedHashMap<>();
        Map<String, Boolean> channel = new LinkedHashMap<>();
        // Root 展示全量 true，Admin 展示 baseline
        boolean root = ROLE_ROOT.equals(roleKey);
        for (String action : knownActions(RESOURCE_CHANNEL)) {
            channel.put(action, root || adminBaselineAllows(RESOURCE_CHANNEL, action));
        }
        grants.put(RESOURCE_CHANNEL, channel);
        return grants;
    }

    private Map<String, Boolean> adminBaselineActions() {
        Map<String, Boolean> actions = new LinkedHashMap<>();
        actions.put(ACTION_READ, true);
        actions.put(ACTION_OPERATE, true);
        actions.put(ACTION_WRITE, true);
        actions.put(ACTION_SENSITIVE_WRITE, false);
        actions.put(ACTION_SECRET_VIEW, false);
        return actions;
    }

    private boolean adminBaselineAllows(String resource, String action) {
        return RESOURCE_CHANNEL.equals(resource)
                && Boolean.TRUE.equals(adminBaselineActions().get(action));
    }

    private List<String> knownResources() {
        return List.of(RESOURCE_CHANNEL);
    }

    private List<String> knownActions(String resource) {
        if (!RESOURCE_CHANNEL.equals(resource)) {
            return List.of();
        }
        return new ArrayList<>(adminBaselineActions().keySet());
    }

    private AuthzPermissionKey parsePermission(String permission) {
        String[] parts = permission.split("\\.", 2);
        if (parts.length != 2 || !knownResources().contains(parts[0]) || !knownActions(parts[0]).contains(parts[1])) {
            // 未登记权限默认拒绝
            return null;
        }
        return new AuthzPermissionKey(parts[0], parts[1]);
    }

    private void ensurePersistenceReady() {
        if (!authzPolicyRepository.isPersistenceAvailable()) {
            // 后续判定立即进入不可用快照
            policySnapshotRef.set(AuthzPolicySnapshot.unavailable());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Authz persistence is not available");
        }
    }

    private String userSubject(Integer userId) {
        return "user:" + (userId == null ? 0 : userId);
    }

    private String roleSubject(String roleKey) {
        return "role:" + roleKey;
    }
}
