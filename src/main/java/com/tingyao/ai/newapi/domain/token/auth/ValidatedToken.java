package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
public class ValidatedToken {

    private final TokenEntity tokenEntity;
    private final UserEntity userEntity;
    private final String rawKey;
    private final Integer specificChannelId;

    public ValidatedToken(TokenEntity tokenEntity, UserEntity userEntity, String rawKey, Integer specificChannelId) {
        this.tokenEntity = tokenEntity;
        this.userEntity = userEntity;
        this.rawKey = rawKey;
        this.specificChannelId = specificChannelId;
    }

    public TokenEntity getTokenEntity() {
        return tokenEntity;
    }

    public UserEntity getUserEntity() {
        return userEntity;
    }

    public String getRawKey() {
        return rawKey;
    }

    public Integer getSpecificChannelId() {
        return specificChannelId;
    }
}
