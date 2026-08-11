package com.tingyao.ai.newapi.domain.systemtask.polling;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.ScheduledSystemTaskHandler;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskProgressReporter;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskPollingService;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskPollingSummary;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
@Component
public class TaskPollingSystemTaskHandler implements ScheduledSystemTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(TaskPollingSystemTaskHandler.class);

    private final NewApiProperties newApiProperties;
    private final TaskRepository taskRepository;
    private final TaskPollingService taskPollingService;
    private final SystemTaskService systemTaskService;
    private final Clock clock;

    public TaskPollingSystemTaskHandler(NewApiProperties newApiProperties,
                                        TaskRepository taskRepository,
                                        TaskPollingService taskPollingService,
                                        SystemTaskService systemTaskService,
                                        Clock clock) {
        this.newApiProperties = newApiProperties;
        this.taskRepository = taskRepository;
        this.taskPollingService = taskPollingService;
        this.systemTaskService = systemTaskService;
        this.clock = clock;
    }

    @Override
    public String type() {
        return SystemTaskConstants.TYPE_ASYNC_TASK_POLL;
    }

    @Override
    public boolean enabled() {
        return newApiProperties.getSystemTask().isAsyncTaskPollEnabled()
                && taskRepository.isPersistenceAvailable()
                && taskRepository.hasUnfinishedTask();
    }

    @Override
    public Duration interval() {
        return Duration.ofSeconds(Math.max(1, newApiProperties.getSystemTask().getAsyncTaskPollIntervalSeconds()));
    }

    @Override
    public Object newPayload() {
        return null;
    }

    @Override
    public void run(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        try {
            SystemTaskProgressReporter reporter = new SystemTaskProgressReporter(
                    systemTaskService, clock, task.getTaskId(), runnerId);
            TaskPollingSummary summary = taskPollingService.pollOnce(reporter::report);
            if (!context.isCancelled()) {
                systemTaskService.finishSucceeded(task.getTaskId(), runnerId, summary);
            }
        } catch (RuntimeException exception) {
            log.warn("Async task polling failed, taskId={}, reason={}", task.getTaskId(), exception.getMessage());
            if (!context.isCancelled()) {
                systemTaskService.finishFailed(task.getTaskId(), runnerId, exception.getMessage());
            }
        }
    }
}
