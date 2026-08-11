package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.relay.route.UserUsableGroupResolver;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 校验令牌指定分组的用户权限和配置有效性。 */
@Component
public class TokenGroupRestrictionPolicy {

    private static final String AUTO_GROUP = "auto";

    private final UserUsableGroupResolver userUsableGroupResolver;
    private final BillingRatioService billingRatioService;

    public TokenGroupRestrictionPolicy(UserUsableGroupResolver userUsableGroupResolver,
                                       BillingRatioService billingRatioService) {
        this.userUsableGroupResolver = userUsableGroupResolver;
        this.billingRatioService = billingRatioService;
    }

    /** 按 Go TokenAuth 顺序校验用户权限和倍率配置。 */
    public void validate(String tokenGroup, String userGroup) {
        if (tokenGroup == null || tokenGroup.isEmpty()) {
            return;
        }

        if (!userUsableGroupResolver.resolve(userGroup).containsKey(tokenGroup)) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN,
                    I18nMessageKeys.TOKEN_GROUP_ACCESS_DENIED,
                    Map.of("Group", tokenGroup)
            );
        }

        // auto 不直接依赖倍率配置，后续由自动分组解析器展开。
        if (!AUTO_GROUP.equals(tokenGroup)
                && !billingRatioService.listConfiguredGroups().contains(tokenGroup)) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN,
                    I18nMessageKeys.TOKEN_GROUP_DEPRECATED,
                    Map.of("Group", tokenGroup)
            );
        }
    }
}
