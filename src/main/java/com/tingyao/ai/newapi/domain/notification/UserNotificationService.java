package com.tingyao.ai.newapi.domain.notification;

import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;

/** Step 27 将在此入口增加真实通知通道与频控。 */
public interface UserNotificationService {

    void notifyUser(UserNotificationMessage message);
}
