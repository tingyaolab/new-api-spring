package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionCreationResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository.RedemptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedemptionManagementServiceTest {

    private RedemptionRepository redemptionRepository;
    private RedemptionManagementService redemptionManagementService;

    @BeforeEach
    void setUp() {
        PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
        redemptionRepository = mock(RedemptionRepository.class);
        when(redemptionRepository.isPersistenceAvailable()).thenReturn(true);
        when(redemptionRepository.insert(any(RedemptionEntity.class))).thenReturn(true);
        redemptionManagementService = new RedemptionManagementService(paymentComplianceService, redemptionRepository);
    }

    @Test
    void createUsesGoDefaultQuotaWhenRequestQuotaIsZero() {
        RedemptionCreationResult result = redemptionManagementService.create(1, "活动", 0, 1, 0L);

        assertThat(result.isSuccessful()).isTrue();
        assertThat(result.getKeys()).hasSize(1);
        ArgumentCaptor<RedemptionEntity> captor = ArgumentCaptor.forClass(RedemptionEntity.class);
        verify(redemptionRepository).insert(captor.capture());
        assertThat(captor.getValue().getQuota()).isEqualTo(100);
        assertThat(captor.getValue().getStatus()).isEqualTo(RedemptionStatus.ENABLED);
        assertThat(captor.getValue().getKey()).hasSize(32);
    }

    @Test
    void updateStatusOnlyCanRestoreUsedCodeToEnabled() {
        RedemptionEntity entity = new RedemptionEntity();
        entity.setId(9);
        entity.setStatus(RedemptionStatus.USED);
        entity.setQuota(100);
        entity.setRedeemedTime(10L);
        entity.setExpiredTime(0L);
        when(redemptionRepository.findById(9)).thenReturn(Optional.of(entity));
        when(redemptionRepository.updateAdministrative(entity)).thenReturn(true);

        RedemptionEntity updated = redemptionManagementService.update(
                9, null, null, RedemptionStatus.ENABLED, null, true);

        assertThat(updated.getStatus()).isEqualTo(RedemptionStatus.ENABLED);
        assertThat(updated.getRedeemedTime()).isEqualTo(10L);
    }

    @Test
    void createRejectsNameLongerThanTwentyUnicodeCodePoints() {
        String name = "a".repeat(21);

        assertThatThrownBy(() -> redemptionManagementService.create(1, name, 100, 1, Instant.now().getEpochSecond() + 60))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Redemption code name length must be between 1-20");
    }
}
