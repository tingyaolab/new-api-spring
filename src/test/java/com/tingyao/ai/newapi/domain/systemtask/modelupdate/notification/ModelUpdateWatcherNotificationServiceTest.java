package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ModelUpdateWatcherNotificationServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserNotificationService userNotificationService = mock(UserNotificationService.class);
    private final ModelUpdateNotificationSuppressor suppressor = mock(ModelUpdateNotificationSuppressor.class);
    private final ModelUpdateNotificationContentBuilder contentBuilder = mock(ModelUpdateNotificationContentBuilder.class);
    private final ModelUpdateWatcherNotificationService service = new ModelUpdateWatcherNotificationService(
            userRepository,
            new NotificationSettingsParser(new ObjectMapper()),
            userNotificationService,
            suppressor,
            contentBuilder,
            Clock.fixed(Instant.ofEpochSecond(2_000_000L), ZoneOffset.UTC));

    @Test
    void notifiesOnlyAdministratorsWhoEnabledTheWatcherSetting() {
        ChannelUpstreamModelUpdateSummary summary = changedSummary();
        UserEntity watcher = user(10, true);
        UserEntity disabledWatcher = user(11, false);
        when(suppressor.shouldNotify(2_000_000L, 1, 0)).thenReturn(true);
        when(userRepository.findEnabledUsersAtOrAboveRole(AuthConstants.ROLE_ADMIN_USER))
                .thenReturn(List.of(watcher, disabledWatcher));
        when(contentBuilder.title()).thenReturn("title");
        ModelUpdateNotificationReport report = new ModelUpdateNotificationReport();
        when(contentBuilder.build(summary, report)).thenReturn("content");
        service.notifyWatchers(summary, report);

        ArgumentCaptor<UserNotificationMessage> messageCaptor =
                ArgumentCaptor.forClass(UserNotificationMessage.class);
        verify(userNotificationService).notifyUser(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getUserId()).isEqualTo(10);
        assertThat(messageCaptor.getValue().getNotificationType()).isEqualTo("channel_update");
        assertThat(messageCaptor.getValue().getContent()).isEqualTo("content");
    }

    @Test
    void doesNotQueryUsersWhenSameSignatureIsSuppressed() {
        ChannelUpstreamModelUpdateSummary summary = changedSummary();
        when(suppressor.shouldNotify(2_000_000L, 1, 0)).thenReturn(false);

        service.notifyWatchers(summary, new ModelUpdateNotificationReport());

        verifyNoInteractions(userRepository, userNotificationService, contentBuilder);
    }

    @Test
    void notifiesWhenOnlyFailuresWereDetected() {
        ChannelUpstreamModelUpdateSummary summary = new ChannelUpstreamModelUpdateSummary();
        summary.increaseCheckedChannels();
        summary.increaseFailedChannels();
        UserEntity watcher = user(10, true);
        when(suppressor.shouldNotify(2_000_000L, 0, 1)).thenReturn(true);
        when(userRepository.findEnabledUsersAtOrAboveRole(AuthConstants.ROLE_ADMIN_USER))
                .thenReturn(List.of(watcher));
        when(contentBuilder.title()).thenReturn("title");
        ModelUpdateNotificationReport report = new ModelUpdateNotificationReport();
        report.recordFailure(7);
        when(contentBuilder.build(summary, report)).thenReturn("failure content");

        service.notifyWatchers(summary, report);

        verify(userNotificationService).notifyUser(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void skipsNotificationWhenNothingChangedAndNothingFailed() {
        service.notifyWatchers(
                new ChannelUpstreamModelUpdateSummary(),
                new ModelUpdateNotificationReport());

        verifyNoInteractions(suppressor, userRepository, userNotificationService, contentBuilder);
    }

    private ChannelUpstreamModelUpdateSummary changedSummary() {
        ChannelUpstreamModelUpdateSummary summary = new ChannelUpstreamModelUpdateSummary();
        summary.increaseCheckedChannels();
        summary.increaseChangedChannels();
        summary.addDetectedAddModels(1);
        return summary;
    }

    private UserEntity user(int id, boolean watcherEnabled) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setSetting("{\"upstream_model_update_notify_enabled\":" + watcherEnabled + "}");
        return user;
    }
}
