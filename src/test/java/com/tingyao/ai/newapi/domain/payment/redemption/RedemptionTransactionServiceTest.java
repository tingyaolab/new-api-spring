package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionRedeemResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository.RedemptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedemptionTransactionServiceTest {

    private RedemptionRepository redemptionRepository;
    private UserRepository userRepository;
    private RedemptionTransactionService redemptionTransactionService;

    @BeforeEach
    void setUp() {
        redemptionRepository = mock(RedemptionRepository.class);
        userRepository = mock(UserRepository.class);
        when(redemptionRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        redemptionTransactionService = new RedemptionTransactionService(redemptionRepository, userRepository);
    }

    @Test
    void redeemUsesLockedCodeThenStatusCasAndAllowsNegativeQuota() {
        RedemptionEntity redemptionEntity = enabledRedemption(-300);
        when(redemptionRepository.findActiveByKeyForUpdate("key-1")).thenReturn(Optional.of(redemptionEntity));
        when(redemptionRepository.markEnabledUsed(eq(19), eq(7), anyLong())).thenReturn(true);
        when(userRepository.adjustQuota(7, -300)).thenReturn(true);

        RedemptionRedeemResult result = redemptionTransactionService.redeem("key-1", 7);

        assertThat(result.getRedemptionId()).isEqualTo(19);
        assertThat(result.getQuota()).isEqualTo(-300);
        verify(redemptionRepository).findActiveByKeyForUpdate("key-1");
        verify(redemptionRepository).markEnabledUsed(eq(19), eq(7), anyLong());
        verify(userRepository).adjustQuota(7, -300);
    }

    @Test
    void redeemRejectsExpiredCodeWithoutChangingQuota() {
        RedemptionEntity redemptionEntity = enabledRedemption(100);
        redemptionEntity.setExpiredTime(Instant.now().getEpochSecond() - 1);
        when(redemptionRepository.findActiveByKeyForUpdate("expired")).thenReturn(Optional.of(redemptionEntity));

        assertThatThrownBy(() -> redemptionTransactionService.redeem("expired", 7))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Redemption failed, please try again later");

        verify(redemptionRepository, never()).markEnabledUsed(19, 7, 0L);
        verify(userRepository, never()).adjustQuota(7, 100);
    }

    private RedemptionEntity enabledRedemption(int quota) {
        RedemptionEntity redemptionEntity = new RedemptionEntity();
        redemptionEntity.setId(19);
        redemptionEntity.setStatus(RedemptionStatus.ENABLED);
        redemptionEntity.setQuota(quota);
        redemptionEntity.setExpiredTime(0L);
        return redemptionEntity;
    }
}
