package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;

/** 筛选模型巡检订阅管理员并复用统一用户通知入口。 */
@Service
public class ModelUpdateWatcherNotificationService {

    private static final Logger log = LoggerFactory.getLogger(ModelUpdateWatcherNotificationService.class);
    private static final String NOTIFICATION_TYPE = "channel_update";

    private final UserRepository userRepository;
    private final NotificationSettingsParser notificationSettingsParser;
    private final UserNotificationService userNotificationService;
    private final ModelUpdateNotificationSuppressor notificationSuppressor;
    private final ModelUpdateNotificationContentBuilder contentBuilder;
    private final Clock clock;

    public ModelUpdateWatcherNotificationService(UserRepository userRepository,
                                                 NotificationSettingsParser notificationSettingsParser,
                                                 UserNotificationService userNotificationService,
                                                 ModelUpdateNotificationSuppressor notificationSuppressor,
                                                 ModelUpdateNotificationContentBuilder contentBuilder,
                                                 Clock clock) {
        this.userRepository = userRepository;
        this.notificationSettingsParser = notificationSettingsParser;
        this.userNotificationService = userNotificationService;
        this.notificationSuppressor = notificationSuppressor;
        this.contentBuilder = contentBuilder;
        this.clock = clock;
    }

    public void notifyWatchers(ChannelUpstreamModelUpdateSummary summary,
                               ModelUpdateNotificationReport report) {
        // Go 仅在存在模型变更或巡检失败时进入通知链路。
        if (summary.getChangedChannels() <= 0 && summary.getFailedChannels() <= 0) {
            return;
        }
        long now = clock.instant().getEpochSecond();
        // 抑制状态先于用户查询更新，与 Go 的失败重试语义一致。
        if (!notificationSuppressor.shouldNotify(
                now, summary.getChangedChannels(), summary.getFailedChannels())) {
            log.info("Upstream model update notification suppressed, changed={}, failed={}",
                    summary.getChangedChannels(), summary.getFailedChannels());
            return;
        }

        List<UserEntity> users;
        try {
            // 候选集只包含启用的管理员与 Root。
            users = userRepository.findEnabledUsersAtOrAboveRole(AuthConstants.ROLE_ADMIN_USER);
        } catch (RuntimeException exception) {
            log.warn("Failed to query upstream model update notification users, reason={}",
                    exception.getMessage());
            return;
        }
        String title = contentBuilder.title();
        String content = contentBuilder.build(summary, report);
        int sentCount = 0;
        for (UserEntity user : users) {
            UserNotificationSettings settings = notificationSettingsParser.parse(user.getSetting());
            // 用户设置中的开关是最终订阅条件。
            if (!settings.isUpstreamModelUpdateNotifyEnabled()) {
                continue;
            }
            // 复用统一入口以继承频控和四类发送通道。
            userNotificationService.notifyUser(new UserNotificationMessage(
                    user.getId(), NOTIFICATION_TYPE, title, content));
            sentCount++;
        }
        log.info("Upstream model update notifications dispatched, count={}", sentCount);
    }
}
