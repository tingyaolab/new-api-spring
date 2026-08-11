package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRegistrationRewardServiceTest {

    @Test
    void applyRewardsCreditsBothUsersOnlyAfterPaymentCompliance() {
        UserRepository userRepository = mock(UserRepository.class);
        LogRepository logRepository = mock(LogRepository.class);
        PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
        BillingDisplaySettingService billingDisplaySettingService = mock(BillingDisplaySettingService.class);
        when(paymentComplianceService.isConfirmed()).thenReturn(true);
        when(billingDisplaySettingService.getSettings()).thenReturn(new BillingDisplaySettings(
                true, BillingDisplayConstants.DISPLAY_TYPE_USD, 1D, 500000D));
        UserEntity inviter = user(9, "inviter");
        when(userRepository.findById(9)).thenReturn(Optional.of(inviter));
        UserRegistrationRewardService service = new UserRegistrationRewardService(
                userRepository,
                logRepository,
                paymentComplianceService,
                billingDisplaySettingService,
                Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneOffset.UTC)
        );

        service.applyRewards(user(21, "alice"), 9, settings(100, 300, 200));

        verify(userRepository).increaseQuota(21, 200);
        verify(userRepository).update(inviter);
        assertThat(inviter.getAffCount()).isEqualTo(1);
        assertThat(inviter.getAffQuota()).isEqualTo(300);
        assertThat(inviter.getAffHistory()).isEqualTo(300);
        ArgumentCaptor<LogEntity> logCaptor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository, org.mockito.Mockito.times(3)).insert(logCaptor.capture());
        List<LogEntity> logs = logCaptor.getAllValues();
        assertThat(logs).extracting(LogEntity::getContent).containsExactly(
                "新用户注册赠送 ＄0.000200 额度",
                "使用邀请码赠送 ＄0.000400 额度",
                "邀请用户赠送 ＄0.000600 额度"
        );
    }

    @Test
    void applyRewardsSkipsInvitationRewardsWhenComplianceIsNotConfirmed() {
        UserRepository userRepository = mock(UserRepository.class);
        PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
        when(paymentComplianceService.isConfirmed()).thenReturn(false);
        UserRegistrationRewardService service = new UserRegistrationRewardService(
                userRepository,
                mock(LogRepository.class),
                paymentComplianceService,
                mock(BillingDisplaySettingService.class),
                Clock.systemUTC()
        );

        service.applyRewards(user(21, "alice"), 9, settings(0, 300, 200));

        verify(userRepository, never()).increaseQuota(21, 200);
        verify(userRepository, never()).findById(9);
        verify(userRepository, never()).update(any(UserEntity.class));
    }

    private RegistrationSettings settings(int newUser, int inviter, int invitee) {
        return new RegistrationSettings(true, true, false, newUser, inviter, invitee, false);
    }

    private UserEntity user(int id, String username) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(id);
        userEntity.setUsername(username);
        userEntity.setAffCount(0);
        userEntity.setAffQuota(0);
        userEntity.setAffHistory(0);
        return userEntity;
    }
}
