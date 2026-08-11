package com.tingyao.ai.newapi.domain.token.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

class TokenIpRestrictionPolicyTest {

    private final TokenIpRestrictionPolicy policy = new TokenIpRestrictionPolicy();

    @Test
    void shouldAllowRequestWhenWhitelistIsEmpty() {
        policy.validate(null, null);
        policy.validate("  \n ", "not-an-ip");
    }

    @Test
    void shouldAllowExactIpAndCidr() {
        policy.validate("192.168.1.10", "192.168.1.10");
        policy.validate("10.0.0.0/24", "10.0.0.86");
        policy.validate("2001:db8::/32", "2001:db8::100");
    }

    @Test
    void shouldParseWhitelistLikeGo() {
        policy.validate(" 192.168.1.10,\n10.0.0.0/24 ", "10.0.0.9");
    }

    @Test
    void shouldIgnoreInvalidRulesAndRejectUnmatchedIp() {
        assertThatThrownBy(() -> policy.validate("invalid\n10.0.0.0/99", "192.168.1.10"))
                .isInstanceOfSatisfying(I18nBusinessException.class, exception ->
                        org.assertj.core.api.Assertions.assertThat(exception.getMessageKey())
                                .isEqualTo(I18nMessageKeys.TOKEN_IP_NOT_ALLOWED));
    }

    @Test
    void shouldRejectInvalidClientIp() {
        assertThatThrownBy(() -> policy.validate("10.0.0.0/24", "client.example.com"))
                .isInstanceOfSatisfying(I18nBusinessException.class, exception ->
                        org.assertj.core.api.Assertions.assertThat(exception.getMessageKey())
                                .isEqualTo(I18nMessageKeys.TOKEN_CLIENT_IP_INVALID));
    }
}
