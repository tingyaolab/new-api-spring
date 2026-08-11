package com.tingyao.ai.newapi.domain.task.notification;

public interface TaskNotificationPublisher {

    void publish(TaskNotificationEvent event);
}
