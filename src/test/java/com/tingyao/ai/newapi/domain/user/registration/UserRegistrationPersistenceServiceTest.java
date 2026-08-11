package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateCodeGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRegistrationPersistenceServiceTest {

    @Test
    void createUserPersistsGoCompatibleDefaults() {
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AffiliateCodeGenerator affiliateCodeGenerator = mock(AffiliateCodeGenerator.class);
        Clock clock = Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneOffset.UTC);
        when(passwordEncoder.encode("password1")).thenReturn("encoded-password");
        when(affiliateCodeGenerator.generate()).thenReturn("A1b2");
        doAnswer(invocation -> {
            invocation.getArgument(0, UserEntity.class).setId(15);
            return null;
        }).when(userRepository).insert(any(UserEntity.class));
        UserRegistrationPersistenceService service = new UserRegistrationPersistenceService(
                userRepository, passwordEncoder, affiliateCodeGenerator, clock);

        UserEntity result = service.createUser("alice", "password1", "", 9, 100);

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).insert(userCaptor.capture());
        UserEntity createdUser = userCaptor.getValue();
        assertThat(result.getId()).isEqualTo(15);
        assertThat(createdUser.getPassword()).isEqualTo("encoded-password");
        assertThat(createdUser.getRole()).isEqualTo(1);
        assertThat(createdUser.getStatus()).isEqualTo(1);
        assertThat(createdUser.getQuota()).isEqualTo(100);
        assertThat(createdUser.getUserGroup()).isEqualTo("default");
        assertThat(createdUser.getAffCode()).isEqualTo("A1b2");
        assertThat(createdUser.getInviterId()).isEqualTo(9);
        assertThat(createdUser.getCreatedAt()).isEqualTo(1785024000L);
    }

    @Test
    void createUserRejectsUsernameExistingEvenWhenSoftDeleted() {
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.existsByUsernameOrEmailIncludingDeleted("alice", "")).thenReturn(true);
        UserRegistrationPersistenceService service = new UserRegistrationPersistenceService(
                userRepository,
                mock(PasswordEncoder.class),
                mock(AffiliateCodeGenerator.class),
                Clock.systemUTC());

        assertThatThrownBy(() -> service.createUser("alice", "password1", "", 0, 0))
                .isInstanceOf(BusinessException.class)
                .hasMessage("User already exists");

        verify(userRepository, never()).insert(any(UserEntity.class));
    }
}
