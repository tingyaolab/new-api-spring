package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.relay.route.UserUsableGroupResolver;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenGroupRestrictionPolicyTest {

    private final UserUsableGroupResolver userUsableGroupResolver = mock(UserUsableGroupResolver.class);
    private final BillingRatioService billingRatioService = mock(BillingRatioService.class);
    private final TokenGroupRestrictionPolicy policy = new TokenGroupRestrictionPolicy(
            userUsableGroupResolver,
            billingRatioService
    );

    @Test
    void validateSkipsEmptyTokenGroup() {
        assertThatCode(() -> policy.validate("", "default")).doesNotThrowAnyException();

        verify(userUsableGroupResolver, never()).resolve("default");
    }

    @Test
    void validateRejectsGroupUnavailableToUser() {
        when(userUsableGroupResolver.resolve("default")).thenReturn(Map.of("default", "默认分组"));

        assertThatThrownBy(() -> policy.validate("vip", "default"))
                .isInstanceOfSatisfying(I18nBusinessException.class, exception -> {
                    assertThat(exception.getMessageKey()).isEqualTo(I18nMessageKeys.TOKEN_GROUP_ACCESS_DENIED);
                    assertThat(exception.getTemplateData()).containsEntry("Group", "vip");
                });

        verify(billingRatioService, never()).listConfiguredGroups();
    }

    @Test
    void validateRejectsWhitespaceTokenGroupAsUnavailable() {
        when(userUsableGroupResolver.resolve("default")).thenReturn(Map.of("default", "默认分组"));

        assertThatThrownBy(() -> policy.validate(" ", "default"))
                .isInstanceOfSatisfying(I18nBusinessException.class, exception ->
                        assertThat(exception.getMessageKey()).isEqualTo(I18nMessageKeys.TOKEN_GROUP_ACCESS_DENIED));
    }

    @Test
    void validateRejectsDeprecatedConfiguredUserGroup() {
        when(userUsableGroupResolver.resolve("default"))
                .thenReturn(Map.of("default", "默认分组", "legacy", "历史分组"));
        when(billingRatioService.listConfiguredGroups()).thenReturn(List.of("default"));

        assertThatThrownBy(() -> policy.validate("legacy", "default"))
                .isInstanceOfSatisfying(I18nBusinessException.class, exception -> {
                    assertThat(exception.getMessageKey()).isEqualTo(I18nMessageKeys.TOKEN_GROUP_DEPRECATED);
                    assertThat(exception.getTemplateData()).containsEntry("Group", "legacy");
                });
    }

    @Test
    void validateAllowsConfiguredGroup() {
        when(userUsableGroupResolver.resolve("default"))
                .thenReturn(Map.of("default", "默认分组", "vip", "vip分组"));
        when(billingRatioService.listConfiguredGroups()).thenReturn(List.of("default", "vip"));

        assertThatCode(() -> policy.validate("vip", "default")).doesNotThrowAnyException();
    }

    @Test
    void validateAllowsUsableAutoGroupWithoutDirectRatio() {
        when(userUsableGroupResolver.resolve("default"))
                .thenReturn(Map.of("default", "默认分组", "auto", "自动分组"));

        assertThatCode(() -> policy.validate("auto", "default")).doesNotThrowAnyException();

        verify(billingRatioService, never()).listConfiguredGroups();
    }
}
