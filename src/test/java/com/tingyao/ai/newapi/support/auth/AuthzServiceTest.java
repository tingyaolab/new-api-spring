package com.tingyao.ai.newapi.support.auth;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.CasbinRuleEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.repository.AuthzPolicyRepository;
import com.tingyao.ai.newapi.web.dto.authz.PermissionCatalogView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthzServiceTest {

    private AuthzPolicyRepository authzPolicyRepository;
    private AuthzService authzService;

    @BeforeEach
    void setUp() {
        authzPolicyRepository = mock(AuthzPolicyRepository.class);
        when(authzPolicyRepository.isPersistenceAvailable()).thenReturn(true);
        authzService = new AuthzService(authzPolicyRepository);
    }

    @Test
    void canUsesRoleBaselineAndUserOverrides() {
        when(authzPolicyRepository.listRules()).thenReturn(List.of(
                rule("role:admin", "channel", "read", "allow"),
                rule("role:admin", "channel", "operate", "allow"),
                rule("role:admin", "channel", "write", "allow"),
                rule("user:42", "channel", "write", "deny"),
                rule("user:42", "channel", "sensitive_write", "allow")
        ));
        authzService.refreshPolicySnapshot();

        assertThat(authzService.can(context(1, AuthConstants.ROLE_ROOT_USER), "channel.secret_view")).isTrue();
        assertThat(authzService.can(context(7, AuthConstants.ROLE_ADMIN_USER), "channel.read")).isTrue();
        assertThat(authzService.can(context(7, AuthConstants.ROLE_ADMIN_USER), "channel.sensitive_write")).isFalse();
        assertThat(authzService.can(context(42, AuthConstants.ROLE_ADMIN_USER), "channel.write")).isFalse();
        assertThat(authzService.can(context(42, AuthConstants.ROLE_ADMIN_USER), "channel.sensitive_write")).isTrue();
    }

    @Test
    void canFailsClosedWhenSnapshotIsUnavailable() {
        // 未加载策略时 Admin 不继承 bootstrap 放行
        assertThat(authzService.can(context(7, AuthConstants.ROLE_ADMIN_USER), "channel.read")).isFalse();
        assertThat(authzService.can(context(1, AuthConstants.ROLE_ROOT_USER), "channel.read")).isTrue();
    }

    @Test
    void setUserPermissionsStoresOnlyAdminBaselineOverrides() {
        when(authzPolicyRepository.listRules()).thenReturn(List.of(
                rule("role:admin", "channel", "read", "allow"),
                rule("role:admin", "channel", "operate", "allow"),
                rule("role:admin", "channel", "write", "allow")
        ));
        // 先加载 Admin baseline，再计算覆盖差异
        authzService.refreshPolicySnapshot();

        // read/operate match baseline and should not be persisted
        authzService.setUserPermissions(42, Map.of("channel", Map.of(
                "read", true,
                "operate", true,
                "write", false,
                "sensitive_write", true,
                "secret_view", false
        )));

        ArgumentCaptor<List<CasbinRuleEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(authzPolicyRepository).replaceUserPolicies(eq("user:42"), eq("channel"), captor.capture());
        List<CasbinRuleEntity> savedRules = captor.getValue();
        assertThat(savedRules).hasSize(2);
        assertThat(savedRules).extracting(CasbinRuleEntity::getV2).containsExactly("write", "sensitive_write");
        assertThat(savedRules).extracting(CasbinRuleEntity::getV3).containsExactly("deny", "allow");
    }

    @Test
    void getCatalogReturnsGoCompatibleShape() {
        PermissionCatalogView catalog = authzService.getCatalog();

        assertThat(catalog.getResources()).hasSize(1);
        assertThat(catalog.getResources().get(0).getResource()).isEqualTo("channel");
        assertThat(catalog.getResources().get(0).getActions()).hasSize(5);
        assertThat(catalog.getRoles()).hasSize(2);
        assertThat(catalog.getRoles().get(1).getGrants().get("channel"))
                .containsEntry("read", true)
                .containsEntry("write", true)
                .containsEntry("sensitive_write", false)
                .containsEntry("secret_view", false);
    }

    private AuthContext context(Integer userId, int role) {
        return new AuthContext(userId, "user-" + userId, "", role, AuthConstants.USER_STATUS_ENABLED, "default", false);
    }

    private CasbinRuleEntity rule(String subject, String resource, String action, String effect) {
        CasbinRuleEntity rule = new CasbinRuleEntity();
        rule.setPtype("p");
        rule.setV0(subject);
        rule.setV1(resource);
        rule.setV2(action);
        rule.setV3(effect);
        rule.setV4("");
        rule.setV5("");
        return rule;
    }
}
