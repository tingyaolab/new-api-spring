package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.runtime.ScheduledSystemTaskHandler;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskHandler;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskRegistry;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskWakeupNotifier;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.repository.SystemTaskRepository;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class SystemTaskRunner implements StartupHook, SystemTaskWakeupNotifier {

    private static final Logger log = LoggerFactory.getLogger(SystemTaskRunner.class);

    private final NewApiProperties newApiProperties;
    private final SystemTaskRegistry systemTaskRegistry;
    private final SystemTaskRepository systemTaskRepository;
    private final SystemTaskService systemTaskService;
    private final Clock clock;

    private ScheduledExecutorService scheduler;
    private ExecutorService workerExecutor;
    private String runnerId;
    private long lastSchedulerSeconds;
    private long lastStaleLockCleanupSeconds;
    private final AtomicBoolean passRunning = new AtomicBoolean(false);

    public SystemTaskRunner(NewApiProperties newApiProperties,
                            SystemTaskRegistry systemTaskRegistry,
                            SystemTaskRepository systemTaskRepository,
                            SystemTaskService systemTaskService,
                            Clock clock) {
        this.newApiProperties = newApiProperties;
        this.systemTaskRegistry = systemTaskRegistry;
        this.systemTaskRepository = systemTaskRepository;
        this.systemTaskService = systemTaskService;
        this.clock = clock;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        NewApiProperties.SystemTask config = newApiProperties.getSystemTask();
        if (!config.isEnabled()) {
            log.info("System task runner skipped because system task is disabled");
            return;
        }
        if (!config.isMasterNode()) {
            log.info("System task runner skipped because this node is not master");
            return;
        }
        if (!systemTaskRepository.isPersistenceAvailable()) {
            log.info("System task runner skipped because persistence is unavailable");
            return;
        }

        this.runnerId = buildRunnerId(config);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(createThreadFactory("system-task-runner"));
        this.workerExecutor = Executors.newFixedThreadPool(Math.max(1, config.getWorkerThreads()),
                createThreadFactory("system-task-worker"));
        long idleIntervalSeconds = Math.max(1, config.getIdleIntervalSeconds());
        scheduler.scheduleAtFixedRate(this::runPassSafely, 0L, idleIntervalSeconds, TimeUnit.SECONDS);
        log.info("System task runner started, runnerId={}, idleIntervalSeconds={}", runnerId, idleIntervalSeconds);
    }

    @Override
    public void wakeup() {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.submit(this::runPassSafely);
        }
    }

    @PreDestroy
    public void shutdown() {
        shutdownExecutor(scheduler);
        shutdownExecutor(workerExecutor);
        log.info("System task runner stopped");
    }

    private void runPassSafely() {
        if (!passRunning.compareAndSet(false, true)) {
            return;
        }
        try {
            runPass();
        } catch (RuntimeException exception) {
            log.warn("System task runner pass failed.", exception);
        } finally {
            passRunning.set(false);
        }
    }

    private void runPass() {
        long now = nowSeconds();
        NewApiProperties.SystemTask config = newApiProperties.getSystemTask();
        if (now - lastStaleLockCleanupSeconds >= Math.max(1, config.getStaleLockIntervalSeconds())) {
            lastStaleLockCleanupSeconds = now;
            systemTaskRepository.expireStaleLocks(now);
        }
        if (now - lastSchedulerSeconds >= Math.max(1, config.getSchedulerIntervalSeconds())) {
            lastSchedulerSeconds = now;
            runScheduler();
        }
        claimPendingTasks();
    }

    private void runScheduler() {
        List<ScheduledSystemTaskHandler> scheduledHandlers = systemTaskRegistry.listScheduledHandlers().stream()
                .filter(ScheduledSystemTaskHandler::enabled)
                .toList();
        List<String> taskTypes = scheduledHandlers.stream()
                .map(SystemTaskHandler::type)
                .toList();
        Map<String, SystemTaskEntity> latestTasks = systemTaskRepository.findLatestByTypes(taskTypes);
        long now = nowSeconds();
        for (ScheduledSystemTaskHandler handler : scheduledHandlers) {
            SystemTaskEntity latestTask = latestTasks.get(handler.type());
            if (latestTask != null && isActiveStatus(latestTask.getStatus())) {
                continue;
            }
            if (latestTask != null && now - latestTask.getUpdatedAt() < handler.interval().toSeconds()) {
                continue;
            }
            systemTaskService.enqueue(handler.type(), handler.newPayload());
        }
    }

    private void claimPendingTasks() {
        List<SystemTaskHandler> handlers = systemTaskRegistry.listHandlers();
        List<String> taskTypes = handlers.stream()
                .map(SystemTaskHandler::type)
                .toList();
        Map<String, SystemTaskEntity> pendingTasks = systemTaskRepository.findEarliestPendingByTypes(taskTypes);
        long now = nowSeconds();
        long lockUntil = now + Math.max(1, newApiProperties.getSystemTask().getLockTtlSeconds());
        for (SystemTaskHandler handler : handlers) {
            SystemTaskEntity pendingTask = pendingTasks.get(handler.type());
            if (pendingTask == null) {
                continue;
            }
            systemTaskRepository.claimTask(pendingTask.getId(), handler.type(), runnerId, now, lockUntil)
                    .ifPresent(claimedTask -> workerExecutor.submit(() -> runClaimedTask(handler, new SystemTask(claimedTask))));
        }
    }

    private void runClaimedTask(SystemTaskHandler handler, SystemTask task) {
        SystemTaskExecutionContext executionContext = new SystemTaskExecutionContext();
        ScheduledFuture<?> heartbeatFuture = scheduler.scheduleAtFixedRate(
                () -> renewLease(task, executionContext),
                heartbeatIntervalSeconds(),
                heartbeatIntervalSeconds(),
                TimeUnit.SECONDS);
        try {
            handler.run(executionContext, task, runnerId);
        } catch (RuntimeException exception) {
            log.warn("System task handler failed, taskId={}, type={}, reason={}",
                    task.getTaskId(), task.getType(), exception.getMessage());
            if (!executionContext.isCancelled()) {
                systemTaskService.finishFailed(task.getTaskId(), runnerId, exception.getMessage());
            }
        } finally {
            heartbeatFuture.cancel(false);
        }
    }

    private void renewLease(SystemTask task, SystemTaskExecutionContext executionContext) {
        try {
            long now = nowSeconds();
            long lockUntil = now + Math.max(1, newApiProperties.getSystemTask().getLockTtlSeconds());
            systemTaskRepository.renewLock(task.getTaskId(), runnerId, now, lockUntil);
        } catch (RuntimeException exception) {
            executionContext.cancel();
            log.warn("System task lease renew failed, taskId={}, type={}, reason={}",
                    task.getTaskId(), task.getType(), exception.getMessage());
        }
    }

    private boolean isActiveStatus(String status) {
        return "pending".equals(status) || "running".equals(status);
    }

    private long heartbeatIntervalSeconds() {
        return Math.max(1, Math.max(1, newApiProperties.getSystemTask().getLockTtlSeconds()) / 3);
    }

    private long nowSeconds() {
        return clock.instant().getEpochSecond();
    }

    private String buildRunnerId(NewApiProperties.SystemTask config) {
        String nodeName = config.getNodeName();
        if (nodeName == null || nodeName.isBlank()) {
            nodeName = "spring-node";
        }
        return nodeName + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private ThreadFactory createThreadFactory(String threadNamePrefix) {
        return new ThreadFactory() {
            private int counter = 0;

            @Override
            public synchronized Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, threadNamePrefix + "-" + (++counter));
                thread.setDaemon(true);
                return thread;
            }
        };
    }

    private void shutdownExecutor(ExecutorService executor) {
        if (executor == null) {
            return;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(Duration.ofSeconds(5).toSeconds(), TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
