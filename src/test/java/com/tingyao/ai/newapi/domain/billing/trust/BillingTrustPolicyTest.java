package com.tingyao.ai.newapi.domain.billing.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BillingTrustPolicyTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final TokenRepository tokenRepository = mock(TokenRepository.class);
    private final BillingTrustPolicy billingTrustPolicy = new BillingTrustPolicy(userRepository, tokenRepository);

    @Test
    void allowsUnlimitedTokenAndSufficientWalletQuota() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user(1001)));
        when(tokenRepository.findByIdAndUserId(10, 1)).thenReturn(Optional.of(unlimitedToken()));

        boolean trusted = billingTrustPolicy.shouldBypassWalletPreConsume(request(), BigDecimal.valueOf(100), false);

        assertThat(trusted).isTrue();
    }

    @Test
    void rejectsFiniteTokenQuotaAtTrustThreshold() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user(1001)));
        when(tokenRepository.findByIdAndUserId(10, 1)).thenReturn(Optional.of(finiteToken(1000)));

        boolean trusted = billingTrustPolicy.shouldBypassWalletPreConsume(request(), BigDecimal.valueOf(100), false);

        assertThat(trusted).isFalse();
    }

    @Test
    void rejectsTaskForcePreConsumeWithoutLoadingQuota() {
        boolean trusted = billingTrustPolicy.shouldBypassWalletPreConsume(request(), BigDecimal.valueOf(100), true);

        assertThat(trusted).isFalse();
        verifyNoInteractions(userRepository, tokenRepository);
    }

    private BillingReserveRequest request() {
        return new BillingReserveRequest("request-1", 1, 10, "gpt-4o", "default", null, 0, 100, 200);
    }

    private UserEntity user(int quota) {
        UserEntity userEntity = new UserEntity();
        userEntity.setQuota(quota);
        return userEntity;
    }

    private TokenEntity unlimitedToken() {
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setUnlimitedQuota(true);
        return tokenEntity;
    }

    private TokenEntity finiteToken(int quota) {
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setUnlimitedQuota(false);
        tokenEntity.setRemainQuota(quota);
        return tokenEntity;
    }
}
