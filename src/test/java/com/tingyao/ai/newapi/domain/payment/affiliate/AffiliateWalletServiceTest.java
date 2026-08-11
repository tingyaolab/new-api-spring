package com.tingyao.ai.newapi.domain.payment.affiliate;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AffiliateWalletServiceTest {

    private AffiliateCodeGenerator affiliateCodeGenerator;
    private BillingDisplaySettingService billingDisplaySettingService;
    private PaymentComplianceService paymentComplianceService;
    private UserRepository userRepository;
    private AffiliateWalletService affiliateWalletService;

    @BeforeEach
    void setUp() {
        affiliateCodeGenerator = mock(AffiliateCodeGenerator.class);
        billingDisplaySettingService = mock(BillingDisplaySettingService.class);
        paymentComplianceService = mock(PaymentComplianceService.class);
        userRepository = mock(UserRepository.class);
        affiliateWalletService = new AffiliateWalletService(
                affiliateCodeGenerator, billingDisplaySettingService, paymentComplianceService, userRepository);
    }

    @Test
    void getAffiliateCodeGeneratesAndPersistsMissingCode() {
        UserEntity userEntity = user(7, null, 0, 100);
        when(userRepository.findById(7)).thenReturn(Optional.of(userEntity));
        when(affiliateCodeGenerator.generate()).thenReturn("Ab12");

        String affiliateCode = affiliateWalletService.getAffiliateCode(7);

        assertThat(affiliateCode).isEqualTo("Ab12");
        verify(userRepository).update(userEntity);
    }

    @Test
    void transferAffiliateQuotaLocksUserAndMovesBothBalances() {
        UserEntity userEntity = user(7, "Ab12", 1_000_000, 200);
        when(billingDisplaySettingService.getSettings())
                .thenReturn(new BillingDisplaySettings(false, "USD", 7.3, 500_000));
        when(userRepository.findByIdForUpdate(7)).thenReturn(Optional.of(userEntity));

        affiliateWalletService.transferAffiliateQuota(7, 600_000);

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(paymentComplianceService).requireConfirmed();
        verify(userRepository).update(userCaptor.capture());
        assertThat(userCaptor.getValue().getAffQuota()).isEqualTo(400_000);
        assertThat(userCaptor.getValue().getQuota()).isEqualTo(600_200);
    }

    @Test
    void transferAffiliateQuotaRejectsInsufficientAffiliateBalance() {
        UserEntity userEntity = user(7, "Ab12", 100, 200);
        when(billingDisplaySettingService.getSettings())
                .thenReturn(new BillingDisplaySettings(false, "USD", 7.3, 500_000));
        when(userRepository.findByIdForUpdate(7)).thenReturn(Optional.of(userEntity));

        assertThatThrownBy(() -> affiliateWalletService.transferAffiliateQuota(7, 500_000))
                .isInstanceOf(BusinessException.class)
                .hasMessage("转移失败：邀请额度不足！");
    }

    private UserEntity user(int id, String affiliateCode, int affiliateQuota, int quota) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(id);
        userEntity.setAffCode(affiliateCode);
        userEntity.setAffQuota(affiliateQuota);
        userEntity.setQuota(quota);
        return userEntity;
    }
}
