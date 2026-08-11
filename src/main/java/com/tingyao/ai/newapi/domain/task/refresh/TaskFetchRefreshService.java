package com.tingyao.ai.newapi.domain.task.refresh;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.lifecycle.TaskStatusAdvanceService;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskFetchRefreshService {

    private static final Logger log = LoggerFactory.getLogger(TaskFetchRefreshService.class);
    // Matches Go constant.ChannelBaseURLs[ChannelTypeGemini].
    private static final String GEMINI_DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com";

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final TaskAdapterRegistry taskAdapterRegistry;
    private final TaskStatusAdvanceService taskStatusAdvanceService;
    private final ObjectMapper objectMapper;

    public TaskFetchRefreshService(ChannelRepository channelRepository,
                                   ChannelKeyCodec channelKeyCodec,
                                   TaskAdapterRegistry taskAdapterRegistry,
                                   TaskStatusAdvanceService taskStatusAdvanceService,
                                   ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.taskStatusAdvanceService = taskStatusAdvanceService;
        this.objectMapper = objectMapper;
    }

    /** 仅对 Go 已确认的 Gemini / Vertex 渠道执行查询时实时刷新。 */
    public TaskEntity refreshIfSupported(TaskEntity task) {
        return refreshWithResultIfSupported(task).getTask();
    }

    public TaskFetchRefreshResult refreshWithResultIfSupported(TaskEntity task) {
        return refresh(task, false);
    }

    /** 后台轮询优先使用任务提交时的渠道密钥。 */
    public void refreshForPolling(TaskEntity task) {
        refreshWithResultForPolling(task);
    }

    /** 内容代理使用提交时密钥重新获取 Vertex operation 结果。 */
    public TaskFetchRefreshResult refreshWithResultForPolling(TaskEntity task) {
        return refresh(task, true);
    }

    private TaskFetchRefreshResult refresh(TaskEntity task, boolean preferSubmittedTaskKey) {
        ChannelEntity channel = loadRealtimeChannel(task);
        if (channel == null) {
            return TaskFetchRefreshResult.skipped(task);
        }
        // Go selects this adapter from the channel type rather than task.platform.
        TaskAdapter adapter = taskAdapterRegistry.find(String.valueOf(channel.getType())).orElse(null);
        if (adapter == null) {
            return TaskFetchRefreshResult.skipped(task);
        }

        try {
            byte[] responseBody = adapter.fetchTask(buildFetchRequest(task, channel, preferSubmittedTaskKey));
            TaskInfo taskInfo = adapter.parseTaskResult(responseBody);
            if (taskInfo != null && taskInfo.getStatus() != null) {
                taskStatusAdvanceService.advance(task, taskInfo);
            }
            if (taskInfo != null) {
                return TaskFetchRefreshResult.refreshed(task, responseBody, taskInfo);
            }
        } catch (RuntimeException exception) {
            // Go returns the persisted task when real-time upstream fetch is unavailable.
            log.debug("Task upstream refresh skipped, taskId={}, channelId={}, reason={}",
                    task.getTaskId(), channel.getId(), exception.getMessage());
        }
        return TaskFetchRefreshResult.skipped(task);
    }

    private ChannelEntity loadRealtimeChannel(TaskEntity task) {
        if (task == null || task.getChannelId() == null || !channelRepository.isPersistenceAvailable()) {
            return null;
        }
        ChannelEntity channel = channelRepository.findById(task.getChannelId()).orElse(null);
        if (channel == null || !supportsRealtimeFetch(channel.getType())) {
            return null;
        }
        return channel;
    }

    private boolean supportsRealtimeFetch(Integer channelType) {
        return channelType != null
                && (channelType == ChannelConstants.TYPE_GEMINI || channelType == ChannelConstants.TYPE_VERTEX_AI);
    }

    private TaskFetchRequest buildFetchRequest(TaskEntity task,
                                               ChannelEntity channel,
                                               boolean preferSubmittedTaskKey) {
        TaskPrivateData privateData = readPrivateData(task);
        Map<String, Object> body = new LinkedHashMap<>();
        // The public ID is only a fallback when the upstream ID was not persisted.
        body.put("task_id", privateData.resolveUpstreamTaskId(task.getTaskId()));
        body.put("action", task.getAction());

        TaskFetchRequest request = new TaskFetchRequest();
        request.setBaseUrl(resolveBaseUrl(channel));
        request.setKey(resolveTaskKey(privateData, channel, preferSubmittedTaskKey));
        request.setBody(body);
        return request;
    }

    private String resolveTaskKey(TaskPrivateData privateData,
                                  ChannelEntity channel,
                                  boolean preferSubmittedTaskKey) {
        // Go 后台轮询复用提交密钥，用户主动查询则使用渠道当前密钥。
        if (preferSubmittedTaskKey && privateData.getKey() != null && !privateData.getKey().isBlank()) {
            return privateData.getKey().trim();
        }
        return channelKeyCodec.decode(channel);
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

    private String resolveBaseUrl(ChannelEntity channel) {
        // An explicitly configured channel URL always overrides the Go default table.
        if (channel.getBaseUrl() != null && !channel.getBaseUrl().isBlank()) {
            return channel.getBaseUrl().trim();
        }
        if (channel.getType() == ChannelConstants.TYPE_GEMINI) {
            return GEMINI_DEFAULT_BASE_URL;
        }
        return "";
    }
}
