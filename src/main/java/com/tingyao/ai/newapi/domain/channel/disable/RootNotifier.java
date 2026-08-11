package com.tingyao.ai.newapi.domain.channel.disable;

/** Root 用户通知接口，事件类型参与用户通知频控。 */
public interface RootNotifier {

    /** 发送 Root 通知，类型格式与 Go NotifyRootUser 保持一致。 */
    void notifyRoot(String notificationType, String subject, String content);
}
