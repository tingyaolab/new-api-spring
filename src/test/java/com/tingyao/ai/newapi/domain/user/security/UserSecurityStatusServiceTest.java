package com.tingyao.ai.newapi.domain.user.security;

import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.web.dto.user.PasskeyStatusView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatusView;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserSecurityStatusServiceTest {

    @Test
    void shouldReturnEnabledTwoFactorStateAndBackupCodeCount() {
        TwoFactorRepository twoFactorRepository = mock(TwoFactorRepository.class);
        PasskeyCredentialRepository passkeyCredentialRepository = mock(PasskeyCredentialRepository.class);
        TwoFactorEntity twoFactorEntity = new TwoFactorEntity();
        twoFactorEntity.setIsEnabled(true);
        twoFactorEntity.setLockedUntil(LocalDateTime.now().plusMinutes(5));
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.of(twoFactorEntity));
        when(twoFactorRepository.countUnusedBackupCodes(7)).thenReturn(4);

        UserSecurityStatusService service = new UserSecurityStatusService(twoFactorRepository, passkeyCredentialRepository);
        TwoFactorStatusView status = service.getTwoFactorStatus(7);

        assertThat(status.isEnabled()).isTrue();
        assertThat(status.isLocked()).isTrue();
        assertThat(status.getBackupCodesRemaining()).isEqualTo(4);
    }

    @Test
    void shouldReturnPasskeyLastUsedTimeOnlyWhenCredentialExists() {
        TwoFactorRepository twoFactorRepository = mock(TwoFactorRepository.class);
        PasskeyCredentialRepository passkeyCredentialRepository = mock(PasskeyCredentialRepository.class);
        LocalDateTime lastUsedAt = LocalDateTime.of(2026, 7, 22, 9, 30);
        PasskeyCredentialEntity credential = new PasskeyCredentialEntity();
        credential.setLastUsedAt(lastUsedAt);
        when(passkeyCredentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));

        UserSecurityStatusService service = new UserSecurityStatusService(twoFactorRepository, passkeyCredentialRepository);
        PasskeyStatusView status = service.getPasskeyStatus(7);

        assertThat(status.isEnabled()).isTrue();
        assertThat(status.getLastUsedAt()).isEqualTo(lastUsedAt);
    }
}
