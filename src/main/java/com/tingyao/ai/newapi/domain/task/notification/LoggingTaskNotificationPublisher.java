package com.tingyao.ai.newapi.domain.task.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingTaskNotificationPublisher implements TaskNotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingTaskNotificationPublisher.class);

    @Override
    public void publish(TaskNotificationEvent event) {
        // 真实用户通知后置，本期只固化终态事件触发点。
        log.info("Task notification placeholder, eventType={}, taskId={}, userId={}, platform={}, action={}, status={}",
                event.getEventType(), event.getTaskId(), event.getUserId(), event.getPlatform(),
                event.getAction(), event.getStatus());
    }
}
