package com.tingyao.ai.newapi.domain.channel.disable;

import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 将 Root 通知转换为统一用户通知，避免维护独立发送链路。 */
@Component
public class RootUserNotificationAdapter implements RootNotifier {

    private static final Logger log = LoggerFactory.getLogger(RootUserNotificationAdapter.class);

    private final UserRepository userRepository;
    private final UserNotificationService userNotificationService;

    public RootUserNotificationAdapter(UserRepository userRepository,
                                       UserNotificationService userNotificationService) {
        this.userRepository = userRepository;
        this.userNotificationService = userNotificationService;
    }

    @Override
    public void notifyRoot(String notificationType, String subject, String content) {
        // Go 按 Root 角色查询用户，不额外要求该用户处于启用状态。
        UserEntity rootUser = userRepository.findFirstByRole(AuthConstants.ROLE_ROOT_USER).orElse(null);
        if (rootUser == null) {
            log.warn("Root notification skipped because root user is missing, type={}", notificationType);
            return;
        }
        // Root 使用与普通用户相同的偏好、频控和通道投递逻辑。
        userNotificationService.notifyUser(new UserNotificationMessage(
                rootUser.getId(), notificationType, subject, content));
    }
}
