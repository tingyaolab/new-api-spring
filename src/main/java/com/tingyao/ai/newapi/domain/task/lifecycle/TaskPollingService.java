package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskPollingService {

    private static final Logger log = LoggerFactory.getLogger(TaskPollingService.class);
    private static final int TIMEOUT_BATCH_SIZE = 100;
    /** 与 Go 的历史任务退款兼容分界保持一致。 */
    private static final long LEGACY_TASK_CUTOFF = 1_740_182_400L;

    private final NewApiProperties newApiProperties;
    private final TaskRepository taskRepository;
    private final TaskAdapterRegistry taskAdapterRegistry;
    private final TaskStatusAdvanceService taskStatusAdvanceService;
    private final TaskFetchRefreshService taskFetchRefreshService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TaskPollingService(NewApiProperties newApiProperties,
                              TaskRepository taskRepository,
                              TaskAdapterRegistry taskAdapterRegistry,
                              TaskStatusAdvanceService taskStatusAdvanceService,
                              TaskFetchRefreshService taskFetchRefreshService,
                              ObjectMapper objectMapper,
                              Clock clock) {
        this.newApiProperties = newApiProperties;
        this.taskRepository = taskRepository;
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.taskStatusAdvanceService = taskStatusAdvanceService;
        this.taskFetchRefreshService = taskFetchRefreshService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public TaskPollingSummary pollOnce(BiConsumer<Integer, Integer> progressReporter) {
        TaskPollingSummary summary = new TaskPollingSummary();
        // 超时清理必须先于常规上游轮询执行。
        sweepTimedOutTasks(summary);
        // 无持久化存储时不能安全推进异步任务状态。
        if (!taskRepository.isPersistenceAvailable()) {
            return summary;
        }

        List<TaskEntity> tasks = taskRepository.findUnfinishedTasks(queryLimit());
        summary.setUnfinishedTasks(tasks.size());
        // 与 Go 一致，按平台汇总后逐个平台完成一次轮询。
        Map<String, List<TaskEntity>> tasksByPlatform = groupByPlatform(tasks);
        int processedPlatforms = 0;
        for (Map.Entry<String, List<TaskEntity>> entry : tasksByPlatform.entrySet()) {
            reportProgress(progressReporter, processedPlatforms, tasksByPlatform.size());
            processedPlatforms++;
            pollPlatform(entry.getKey(), entry.getValue(), summary);
        }
        reportProgress(progressReporter, tasksByPlatform.size(), tasksByPlatform.size());
        return summary;
    }

    private void sweepTimedOutTasks(TaskPollingSummary summary) {
        int timeoutMinutes = newApiProperties.getSystemTask().getAsyncTaskTimeoutMinutes();
        // 关闭超时策略时只保留正常上游状态轮询。
        if (timeoutMinutes <= 0 || !taskRepository.isPersistenceAvailable()) {
            return;
        }
        long cutoff = clock.instant().getEpochSecond() - timeoutMinutes * 60L;
        for (TaskEntity task : taskRepository.findTimedOutUnfinishedTasks(cutoff, TIMEOUT_BATCH_SIZE)) {
            TaskInfo timeout = new TaskInfo();
            timeout.setStatus(TaskStatus.FAILURE);
            timeout.setProgress("100%");
            boolean legacyTask = isLegacyTask(task);
            timeout.setSkipFailureRefund(legacyTask);
            timeout.setFailReason(timeoutFailureReason(timeoutMinutes, legacyTask));
            if (taskStatusAdvanceService.advance(task, timeout)) {
                summary.increaseTimedOutTasks();
                log.info("Task timeout compensated, taskId={}, timeoutMinutes={}, legacy={}",
                        task.getTaskId(), timeoutMinutes, legacyTask);
            }
        }
    }

    private boolean isLegacyTask(TaskEntity task) {
        return task.getSubmitTime() != null
                && task.getSubmitTime() > 0L
                && task.getSubmitTime() < LEGACY_TASK_CUTOFF;
    }

    private String timeoutFailureReason(int timeoutMinutes, boolean legacyTask) {
        if (legacyTask) {
            return "Task timed out for a legacy task; refund was skipped, contact administrator";
        }
        return "Task timed out after " + timeoutMinutes + " minutes";
    }

    private Map<String, List<TaskEntity>> groupByPlatform(List<TaskEntity> tasks) {
        Map<String, List<TaskEntity>> result = new LinkedHashMap<>();
        for (TaskEntity task : tasks) {
            // 历史空平台仍保留为独立分组，避免混入其他适配器。
            String platform = task.getPlatform() == null ? "" : task.getPlatform().trim().toLowerCase();
            result.computeIfAbsent(platform, ignored -> new java.util.ArrayList<>()).add(task);
        }
        return result;
    }

    private void pollPlatform(String platform, List<TaskEntity> tasks, TaskPollingSummary summary) {
        // Midjourney 由专用任务链路轮询。
        if ("midjourney".equals(platform)) {
            summary.increaseSkippedTasks();
            return;
        }
        if (isVeoPlatform(platform)) {
            pollVeoTasks(tasks, summary);
            return;
        }
        TaskAdapter adapter = taskAdapterRegistry.find(platform).orElse(null);
        if (adapter == null) {
            for (TaskEntity ignored : tasks) {
                summary.increaseSkippedTasks();
            }
            log.warn("Task polling skipped because platform adapter is unavailable, platform={}, taskCount={}",
                    platform, tasks.size());
            return;
        }

        summary.increasePlatformsScanned();
        for (TaskEntity task : tasks) {
            try {
                // 其他已实现平台保留原有适配器轮询方式。
                TaskInfo taskInfo = adapter.parseTaskResult(adapter.fetchTask(buildFetchRequest(task)));
                taskStatusAdvanceService.advance(task, taskInfo);
            } catch (RuntimeException exception) {
                summary.increaseFailedTasks();
                log.warn("Task polling failed, taskId={}, platform={}, reason={}",
                        task.getTaskId(), platform, exception.getMessage());
            }
        }
    }

    private void pollVeoTasks(List<TaskEntity> tasks, TaskPollingSummary summary) {
        summary.increasePlatformsScanned();
        for (TaskEntity task : tasks) {
            try {
                // Veo 查询必须从任务所属渠道恢复基础地址与提交时密钥。
                taskFetchRefreshService.refreshForPolling(task);
            } catch (RuntimeException exception) {
                summary.increaseFailedTasks();
                log.warn("Veo task polling failed, taskId={}, reason={}", task.getTaskId(), exception.getMessage());
            }
        }
    }

    private boolean isVeoPlatform(String platform) {
        // 任务表持久化的是渠道类型字符串。
        return String.valueOf(ChannelConstants.TYPE_GEMINI).equals(platform)
                || String.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(platform);
    }

    private TaskFetchRequest buildFetchRequest(TaskEntity task) {
        TaskFetchRequest request = new TaskFetchRequest();
        // 上游任务标识不应替换为对外公开 task_id。
        TaskPrivateData privateData = readPrivateData(task);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("task_id", privateData.resolveUpstreamTaskId(task.getTaskId()));
        body.put("action", task.getAction());
        request.setBody(body);
        request.setKey(privateData.getKey());
        return request;
    }

    private TaskPrivateData readPrivateData(TaskEntity task) {
        try {
            if (task.getPrivateData() == null || task.getPrivateData().isBlank()) {
                return new TaskPrivateData();
            }
            return objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Task private data is invalid", exception);
        }
    }

    private int queryLimit() {
        return Math.max(1, Math.min(newApiProperties.getSystemTask().getAsyncTaskPollQueryLimit(), 5000));
    }

    private void reportProgress(BiConsumer<Integer, Integer> progressReporter, int processed, int total) {
        if (progressReporter != null) {
            progressReporter.accept(processed, total);
        }
    }
}
