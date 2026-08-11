package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import org.springframework.stereotype.Component;

/** 将已验证令牌转换为 Relay 使用的令牌上下文。 */
@Component
public class TokenContextFactory {

    public TokenContext create(ValidatedToken validatedToken) {
        TokenEntity tokenEntity = validatedToken.getTokenEntity();
        return new TokenContext(
                tokenEntity.getId(),
                tokenEntity.getUserId(),
                tokenEntity.getName(),
                tokenEntity.getRemainQuota(),
                tokenEntity.getUsedQuota(),
                Boolean.TRUE.equals(tokenEntity.getUnlimitedQuota()),
                Boolean.TRUE.equals(tokenEntity.getModelLimitsEnabled()),
                tokenEntity.getModelLimits(),
                validatedToken.getUserEntity().getUserGroup(),
                tokenEntity.getTokenGroup(),
                Boolean.TRUE.equals(tokenEntity.getCrossGroupRetry()),
                validatedToken.getSpecificChannelId(),
                tokenEntity.getExpiredTime() == null ? -1L : tokenEntity.getExpiredTime(),
                false
        );
    }
}
