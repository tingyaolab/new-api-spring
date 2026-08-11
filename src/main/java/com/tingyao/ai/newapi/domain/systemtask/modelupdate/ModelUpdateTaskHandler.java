package com.tingyao.ai.newapi.domain.systemtask.modelupdate;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateResult;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateService;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification.ModelUpdateWatcherNotificationService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.ScheduledSystemTaskHandler;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskExecutionContext;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskJsonService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskLockLostException;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskProgressReporter;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
/** 执行定时或手动的上游模型巡检任务。 */
@Component
public class ModelUpdateTaskHandler implements ScheduledSystemTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(ModelUpdateTaskHandler.class);

    private final NewApiProperties newApiProperties;
    private final ChannelRepository channelRepository;
    private final ChannelUpstreamModelUpdateService channelUpstreamModelUpdateService;
    private final SystemTaskService systemTaskService;
    private final SystemTaskJsonService jsonService;
    private final ModelUpdateWatcherNotificationService notificationService;
    private final Clock clock;

    public ModelUpdateTaskHandler(NewApiProperties newApiProperties,
                                  ChannelRepository channelRepository,
                                  ChannelUpstreamModelUpdateService channelUpstreamModelUpdateService,
                                  SystemTaskService systemTaskService,
                                  SystemTaskJsonService jsonService,
                                  ModelUpdateWatcherNotificationService notificationService,
                                  Clock clock) {
        this.newApiProperties = newApiProperties;
        this.channelRepository = channelRepository;
        this.channelUpstreamModelUpdateService = channelUpstreamModelUpdateService;
        this.systemTaskService = systemTaskService;
        this.jsonService = jsonService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    @Override
    public String type() {
        return SystemTaskConstants.TYPE_MODEL_UPDATE;
    }

    /** 调度开关沿用系统任务配置。 */
    @Override
    public boolean enabled() {
        return newApiProperties.getSystemTask().isModelUpdateEnabled();
    }

    @Override
    public Duration interval() {
        int minutes = Math.max(1, newApiProperties.getSystemTask().getModelUpdateIntervalMinutes());
        return Duration.ofMinutes(minutes);
    }

    /** 手动任务由 API 写入 manual=true。 */
    @Override
    public Object newPayload() {
        return new ModelUpdatePayload(false);
    }

    /** 任务终态由当前持有锁的执行器写回。 */
    @Override
    public void run(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        try {
            ChannelUpstreamModelUpdateSummary summary = runModelUpdates(context, task, runnerId);
            if (!context.isCancelled()) {
                systemTaskService.finishSucceeded(task.getTaskId(), runnerId, summary);
            }
        } catch (SystemTaskLockLostException lockLostException) {
            log.warn("System task lock lost, taskId={}, type={}", task.getTaskId(), task.getType());
        } catch (RuntimeException exception) {
            log.warn("System task failed, taskId={}, type={}, reason={}",
                    task.getTaskId(), task.getType(), exception.getMessage());
            if (!context.isCancelled()) {
                systemTaskService.finishFailed(task.getTaskId(), runnerId, exception.getMessage());
            }
        }
    }

    private ChannelUpstreamModelUpdateSummary runModelUpdates(SystemTaskExecutionContext context,
                                                              SystemTask task,
                                                              String runnerId) {
        ModelUpdatePayload payload = jsonService.readJson(task.getPayload(), ModelUpdatePayload.class);
        boolean manual = payload.isManual();
        // 手动巡检强制检查但不自动应用，定时巡检语义相反。
        boolean force = manual;
        boolean allowAutoApply = !manual;
        List<ChannelEntity> channels = channelRepository.listEnabledChannels();
        ChannelUpstreamModelUpdateSummary summary = new ChannelUpstreamModelUpdateSummary();
        ModelUpdateNotificationReport notificationReport = new ModelUpdateNotificationReport();
        SystemTaskProgressReporter reporter = new SystemTaskProgressReporter(systemTaskService, clock, task.getTaskId(), runnerId);
        int total = channels.size();
        for (int index = 0; index < total; index++) {
            // Go 在失去任务租约后退出扫描，但仍保留已完成部分的汇总。
            if (context.isCancelled()) {
                break;
            }
            reporter.report(index, total);
            ChannelEntity channel = channels.get(index);
            if (!channelUpstreamModelUpdateService.isCheckEnabled(channel)) {
                continue;
            }
            summary.increaseCheckedChannels();
            try {
                ChannelUpstreamModelUpdateResult result = channelUpstreamModelUpdateService.checkAndPersist(
                        channel,
                        force,
                        allowAutoApply);
                if (result.isSkippedByInterval()) {
                    continue;
                }
                summary.addDetectedAddModels(result.getAddModels().size() + result.getAutoAddedModels());
                summary.addDetectedRemoveModels(result.getRemoveModels().size());
                summary.addAutoAddedModels(result.getAutoAddedModels());
                if (result.changedModelCount() > 0) {
                    // 自动新增只计数，不进入待新增模型示例。
                    summary.increaseChangedChannels();
                    notificationReport.recordChange(
                            channel.getName(),
                            result.getAddModels(),
                            result.getRemoveModels(),
                            result.getAutoAddedModels());
                }
            } catch (RuntimeException exception) {
                summary.increaseFailedChannels();
                notificationReport.recordFailure(channel.getId());
                log.warn("Upstream model update check failed, channelId={}, channelName={}, reason={}",
                        channel.getId(), channel.getName(), exception.getMessage());
            }
        }
        if (!context.isCancelled()) {
            reporter.report(total, total);
        }
        log.info("Upstream model update task completed, checked={}, changed={}, failed={}",
                summary.getCheckedChannels(), summary.getChangedChannels(), summary.getFailedChannels());
        // 通知服务自行处理无变化、重复结果和投递失败。
        notificationService.notifyWatchers(summary, notificationReport);
        return summary;
    }
}
