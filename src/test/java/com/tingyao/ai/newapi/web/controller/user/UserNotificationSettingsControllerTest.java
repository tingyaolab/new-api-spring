package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.notification.UserNotificationSettingsService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettingsUpdateCommand;
import com.tingyao.ai.newapi.web.dto.notification.UserNotificationSettingsRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserNotificationSettingsControllerTest {

    @AfterEach
    void clearContext() {
        AuthContextHolder.clear();
    }

    @Test
    void updatesCurrentUsersNotificationSettings() {
        UserNotificationSettingsService service = mock(UserNotificationSettingsService.class);
        UserNotificationSettingsController controller = new UserNotificationSettingsController(service);
        AuthContextHolder.set(new AuthContext(7, "user", "User", 1, 1, "default", false));
        UserNotificationSettingsRequest request = new UserNotificationSettingsRequest();
        request.setNotifyType("email");
        request.setQuotaWarningThreshold(BigDecimal.valueOf(100));
        request.setNotificationEmail("notify@example.com");

        controller.update(request);

        ArgumentCaptor<UserNotificationSettingsUpdateCommand> commandCaptor = ArgumentCaptor.forClass(
                UserNotificationSettingsUpdateCommand.class);
        verify(service).update(org.mockito.ArgumentMatchers.eq(7), commandCaptor.capture());
        assertThat(commandCaptor.getValue().getNotifyType()).isEqualTo("email");
        assertThat(commandCaptor.getValue().getNotificationEmail()).isEqualTo("notify@example.com");
    }

    @Test
    void rejectsMissingAuthenticationContext() {
        UserNotificationSettingsController controller = new UserNotificationSettingsController(
                mock(UserNotificationSettingsService.class));

        assertThatThrownBy(() -> controller.update(new UserNotificationSettingsRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Authentication required");
    }
}
