package com.tingyao.ai.newapi.domain.channel.disable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RootUserNotificationAdapterTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserNotificationService userNotificationService = mock(UserNotificationService.class);
    private final RootUserNotificationAdapter adapter = new RootUserNotificationAdapter(userRepository, userNotificationService);

    @Test
    void delegatesRootNotificationToUnifiedUserServiceWithOriginalType() {
        UserEntity rootUser = new UserEntity();
        rootUser.setId(100);
        when(userRepository.findFirstByRole(AuthConstants.ROLE_ROOT_USER)).thenReturn(Optional.of(rootUser));

        adapter.notifyRoot("channel_update_7_2", "Channel disabled", "Reason");

        ArgumentCaptor<UserNotificationMessage> messageCaptor = ArgumentCaptor.forClass(UserNotificationMessage.class);
        verify(userNotificationService).notifyUser(messageCaptor.capture());
        UserNotificationMessage message = messageCaptor.getValue();
        assertThat(message.getUserId()).isEqualTo(100);
        assertThat(message.getNotificationType()).isEqualTo("channel_update_7_2");
        assertThat(message.getTitle()).isEqualTo("Channel disabled");
    }

    @Test
    void skipsDeliveryWhenRootUserDoesNotExist() {
        when(userRepository.findFirstByRole(AuthConstants.ROLE_ROOT_USER)).thenReturn(Optional.empty());

        adapter.notifyRoot("channel_test", "Done", "Content");

        verifyNoInteractions(userNotificationService);
    }
}
