package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WalletFundingServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final TokenRepository tokenRepository = mock(TokenRepository.class);
    private final WalletFundingService walletFundingService = new WalletFundingService(userRepository, tokenRepository);

    @Test
    void reserveSynchronizesUserAndTokenQuota() {
        when(userRepository.reserveQuota(1, 300)).thenReturn(true);
        when(tokenRepository.reserveQuota(10, 300)).thenReturn(true);

        walletFundingService.reserve(1, 10, 300);

        verify(userRepository).reserveQuota(1, 300);
        verify(tokenRepository).reserveQuota(10, 300);
    }

    @Test
    void refundSynchronizesUserAndTokenQuota() {
        when(userRepository.refundQuota(1, 120)).thenReturn(true);
        when(tokenRepository.refundQuota(10, 120)).thenReturn(true);

        walletFundingService.refund(1, 10, 120);

        verify(userRepository).refundQuota(1, 120);
        verify(tokenRepository).refundQuota(10, 120);
    }

    @Test
    void reserveRejectsWhenTokenQuotaIsNotEnough() {
        when(userRepository.reserveQuota(1, 300)).thenReturn(true);
        when(tokenRepository.reserveQuota(10, 300)).thenReturn(false);

        assertThatThrownBy(() -> walletFundingService.reserve(1, 10, 300))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token quota is not enough");
    }
}
