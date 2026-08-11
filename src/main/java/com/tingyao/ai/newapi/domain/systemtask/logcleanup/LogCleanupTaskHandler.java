package com.tingyao.ai.newapi.domain.systemtask.logcleanup;

import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupPayload;
import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupResult;
import com.tingyao.ai.newapi.domain.systemtask.logcleanup.LogCleanupState;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskHandler;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskLockLostException;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
@Component
public class LogCleanupTaskHandler implements SystemTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(LogCleanupTaskHandler.class);

    private final LogRepository logRepository;
    private final SystemTaskService systemTaskService;
    private final SystemTaskJsonService jsonService;

    public LogCleanupTaskHandler(LogRepository logRepository,
                                 SystemTaskService systemTaskService,
                                 SystemTaskJsonService jsonService) {
        this.logRepository = logRepository;
        this.systemTaskService = systemTaskService;
        this.jsonService = jsonService;
    }

    @Override
    public String type() {
        return SystemTaskConstants.TYPE_LOG_CLEANUP;
    }

    @Override
    public void run(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        try {
            runCleanup(context, task, runnerId);
        } catch (SystemTaskLockLostException lockLostException) {
            log.warn("System task lock lost, taskId={}, type={}", task.getTaskId(), task.getType());
        } catch (RuntimeException exception) {
            failTask(task, runnerId, exception);
        }
    }

    private void runCleanup(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        LogCleanupPayload payload = jsonService.readJson(task.getPayload(), LogCleanupPayload.class);
        if (payload.getTargetTimestamp() <= 0L) {
            failTask(task, runnerId, new IllegalArgumentException("target timestamp is required"));
            return;
        }
        if (payload.getBatchSize() <= 0) {
            payload.setBatchSize(LogCleanupPayload.DEFAULT_BATCH_SIZE);
        }

        LogCleanupState state = jsonService.readJson(task.getState(), LogCleanupState.class);
        while (!context.isCancelled()) {
            long remaining = logRepository.countBefore(payload.getTargetTimestamp());
            syncStateFromRemaining(state, remaining);
            systemTaskService.updateState(task.getTaskId(), runnerId, state);
            if (state.getRemaining() == 0L) {
                break;
            }
            boolean progressed = deleteBatchLoop(context, task, runnerId, payload, state);
            if (!progressed) {
                failTask(task, runnerId, new IllegalStateException("no log rows were deleted"));
                return;
            }
        }
        if (context.isCancelled()) {
            return;
        }
        state.setRemaining(0L);
        state.setProgress(100);
        if (state.getTotal() < state.getProcessed()) {
            state.setTotal(state.getProcessed());
        }
        systemTaskService.updateState(task.getTaskId(), runnerId, state);
        systemTaskService.finishSucceeded(task.getTaskId(), runnerId, new LogCleanupResult(state.getProcessed()));
    }

    private boolean deleteBatchLoop(SystemTaskExecutionContext context,
                                    SystemTask task,
                                    String runnerId,
                                    LogCleanupPayload payload,
                                    LogCleanupState state) {
        boolean progressed = false;
        while (!context.isCancelled() && state.getRemaining() > 0L) {
            int rowsAffected = logRepository.deleteBatchBefore(payload.getTargetTimestamp(), payload.getBatchSize());
            if (rowsAffected <= 0) {
                break;
            }
            progressed = true;
            state.setProcessed(state.getProcessed() + rowsAffected);
            if (state.getTotal() < state.getProcessed()) {
                state.setTotal(state.getProcessed());
            }
            if (state.getRemaining() > rowsAffected) {
                state.setRemaining(state.getRemaining() - rowsAffected);
            } else {
                state.setRemaining(0L);
            }
            state.setProgress(calculateProgress(state.getProcessed(), state.getTotal()));
            systemTaskService.updateState(task.getTaskId(), runnerId, state);
        }
        return progressed;
    }

    private void syncStateFromRemaining(LogCleanupState state, long remaining) {
        if (state.getTotal() <= 0L) {
            state.setTotal(remaining);
            state.setProcessed(0L);
        } else {
            long processedFromRemaining = state.getTotal() - remaining;
            if (processedFromRemaining > state.getProcessed()) {
                state.setProcessed(processedFromRemaining);
            }
        }
        if (state.getProcessed() < 0L) {
            state.setProcessed(0L);
        }
        state.setRemaining(remaining);
        state.setProgress(calculateProgress(state.getProcessed(), state.getTotal()));
    }

    private int calculateProgress(long processed, long total) {
        if (total <= 0L) {
            return 100;
        }
        if (processed <= 0L) {
            return 0;
        }
        if (processed >= total) {
            return 100;
        }
        return (int) (processed * 100L / total);
    }

    private void failTask(SystemTask task, String runnerId, RuntimeException exception) {
        log.warn("System task failed, taskId={}, type={}, reason={}",
                task.getTaskId(), task.getType(), exception.getMessage());
        try {
            systemTaskService.finishFailed(task.getTaskId(), runnerId, exception.getMessage());
        } catch (SystemTaskLockLostException lockLostException) {
            log.warn("System task failure state skipped because lock was lost, taskId={}", task.getTaskId());
        }
    }
}
