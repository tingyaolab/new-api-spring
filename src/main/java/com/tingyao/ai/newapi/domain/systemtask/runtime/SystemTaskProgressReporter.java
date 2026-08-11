package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
public class SystemTaskProgressReporter {

    private static final Duration MIN_WRITE_INTERVAL = Duration.ofSeconds(2);

    private final SystemTaskService systemTaskService;
    private final Clock clock;
    private final String taskId;
    private final String runnerId;

    private Instant lastWriteAt;
    private int lastProgress = -1;

    public SystemTaskProgressReporter(SystemTaskService systemTaskService,
                                      Clock clock,
                                      String taskId,
                                      String runnerId) {
        this.systemTaskService = systemTaskService;
        this.clock = clock;
        this.taskId = taskId;
        this.runnerId = runnerId;
    }

    public void report(int processed, int total) {
        int progress = calculateProgress(processed, total);
        if (progress < 100 && progress == lastProgress) {
            return;
        }
        Instant now = clock.instant();
        if (progress < 100 && lastWriteAt != null
                && Duration.between(lastWriteAt, now).compareTo(MIN_WRITE_INTERVAL) < 0) {
            return;
        }
        lastWriteAt = now;
        lastProgress = progress;
        systemTaskService.updateState(taskId, runnerId, new SystemTaskProgress(total, processed, progress));
    }

    private int calculateProgress(int processed, int total) {
        if (total <= 0) {
            return 100;
        }
        if (processed <= 0) {
            return 0;
        }
        if (processed >= total) {
            return 100;
        }
        return Math.max(0, Math.min(100, processed * 100 / total));
    }
}
