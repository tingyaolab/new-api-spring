package com.tingyao.ai.newapi.domain.systemtask.channeltest;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.ChannelUpstreamException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.channel.disable.RootNotifier;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestOutcome;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestService;
import com.tingyao.ai.newapi.domain.systemtask.channeltest.ChannelTestPayload;
import com.tingyao.ai.newapi.domain.systemtask.channeltest.ChannelTestSummary;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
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
@Component
public class ChannelTestTaskHandler implements ScheduledSystemTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(ChannelTestTaskHandler.class);
    private static final String MODE_SCHEDULED_ALL = "scheduled_all";

    private final NewApiProperties newApiProperties;
    private final ChannelRepository channelRepository;
    private final ChannelTestService channelTestService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final RootNotifier rootNotifier;
    private final SystemTaskService systemTaskService;
    private final SystemTaskJsonService jsonService;
    private final Clock clock;

    public ChannelTestTaskHandler(NewApiProperties newApiProperties,
                                  ChannelRepository channelRepository,
                                  ChannelTestService channelTestService,
                                  ChannelDisableTrigger channelDisableTrigger,
                                  RootNotifier rootNotifier,
                                  SystemTaskService systemTaskService,
                                  SystemTaskJsonService jsonService,
                                  Clock clock) {
        this.newApiProperties = newApiProperties;
        this.channelRepository = channelRepository;
        this.channelTestService = channelTestService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.rootNotifier = rootNotifier;
        this.systemTaskService = systemTaskService;
        this.jsonService = jsonService;
        this.clock = clock;
    }

    @Override
    public String type() {
        return SystemTaskConstants.TYPE_CHANNEL_TEST;
    }

    @Override
    public boolean enabled() {
        return newApiProperties.getSystemTask().isChannelTestEnabled();
    }

    @Override
    public Duration interval() {
        int minutes = Math.max(1, newApiProperties.getSystemTask().getChannelTestIntervalMinutes());
        return Duration.ofMinutes(minutes);
    }

    @Override
    public Object newPayload() {
        return new ChannelTestPayload("", false);
    }

    @Override
    public void run(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        try {
            ChannelTestSummary summary = runChannelTests(context, task, runnerId);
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

    private ChannelTestSummary runChannelTests(SystemTaskExecutionContext context, SystemTask task, String runnerId) {
        ChannelTestPayload payload = jsonService.readJson(task.getPayload(), ChannelTestPayload.class);
        List<ChannelEntity> channels = selectChannels(payload, channelRepository.listSystemTestChannels());
        ChannelTestSummary summary = new ChannelTestSummary();
        SystemTaskProgressReporter reporter = new SystemTaskProgressReporter(systemTaskService, clock, task.getTaskId(), runnerId);
        int total = channels.size();
        for (int index = 0; index < total; index++) {
            if (context.isCancelled()) {
                return summary;
            }
            reporter.report(index, total);
            ChannelEntity channel = channels.get(index);
            ChannelTestOutcome outcome = channelTestService.testChannel(channel.getId(), null);
            summary.increaseTested();
            if (outcome.isSuccess()) {
                summary.increaseSucceeded();
                if (ChannelConstants.STATUS_AUTO_DISABLED == safeStatus(channel)) {
                    summary.increaseEnabled();
                }
            } else {
                summary.increaseFailed();
                if (triggerDisableOnFailure(channel, outcome)) {
                    summary.increaseDisabled();
                }
            }
            channelRepository.updateResponseTime(channel.getId(), outcome.getTimeMs(), clock.instant().getEpochSecond());
        }
        if (!context.isCancelled()) {
            reporter.report(total, total);
        }
        if (payload.isNotify() && !context.isCancelled()) {
            notifyRootAfterChannelTest();
        }
        return summary;
    }

    /**
     * 对齐 Go 手工全量测试结束后的 Root 通知，通知失败不影响测试任务结果。
     */
    private void notifyRootAfterChannelTest() {
        try {
            rootNotifier.notifyRoot(
                    SystemTaskConstants.TYPE_CHANNEL_TEST,
                    "通道测试完成",
                    "所有通道测试已完成"
            );
        } catch (RuntimeException exception) {
            log.warn("Channel test root notification failed, reason={}", exception.getMessage());
        }
    }

    private List<ChannelEntity> selectChannels(ChannelTestPayload payload, List<ChannelEntity> channels) {
        String mode = payload.getMode();
        if (mode == null || mode.isBlank() || MODE_SCHEDULED_ALL.equals(mode)) {
            return channels;
        }
        return channels;
    }

    private int safeStatus(ChannelEntity channel) {
        return channel.getStatus() == null ? 0 : channel.getStatus();
    }

    /**
     * 对齐 Go performChannelTests：批量/定时测试失败才触发自动禁用判定，单通道手动测试不禁用。
     */
    private boolean triggerDisableOnFailure(ChannelEntity channel, ChannelTestOutcome outcome) {
        if (safeStatus(channel) != ChannelConstants.STATUS_ENABLED
                || channel.getAutoBan() == null
                || channel.getAutoBan() != 1) {
            return false;
        }
        if (outcome.getUpstreamStatusCode() != null && outcome.getUpstreamStatusCode() >= 300) {
            channelDisableTrigger.triggerAsyncOnUpstreamStatus(
                    channel,
                    false,
                    outcome.getUsingKey(),
                    outcome.getUpstreamStatusCode(),
                    outcome.getUpstreamBody()
            );
            return true;
        }
        if (outcome.getUpstreamStatusCode() != null) {
            channelDisableTrigger.triggerAsync(channel, false, outcome.getUsingKey(),
                    new ChannelUpstreamException(
                            outcome.getUpstreamStatusCode(),
                            outcome.getErrorCode(),
                            false,
                            outcome.getMessage()
                    ));
            return true;
        }
        if (outcome.isLocalError()) {
            channelDisableTrigger.triggerAsync(channel, false, outcome.getUsingKey(),
                    new RuntimeException(outcome.getMessage()));
            return true;
        }
        return false;
    }
}
