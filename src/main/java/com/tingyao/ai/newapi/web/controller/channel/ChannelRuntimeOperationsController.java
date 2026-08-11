package com.tingyao.ai.newapi.web.controller.channel;

import com.tingyao.ai.newapi.domain.channel.test.ChannelTestOutcome;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestService;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelApplyAllResult;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelApplyResult;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateResult;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateService;
import com.tingyao.ai.newapi.domain.systemtask.channeltest.ChannelTestPayload;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskConstants;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTaskEnqueueResult;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.ModelUpdatePayload;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.RequirePermission;
import com.tingyao.ai.newapi.web.dto.channel.ChannelUpstreamModelUpdateRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 承载渠道测试任务与上游模型更新运维接口。 */
@RestController
@AdminAuth
@RequestMapping("/api/channel")
public class ChannelRuntimeOperationsController {

    private final ChannelTestService channelTestService;
    private final SystemTaskService systemTaskService;
    private final ChannelRepository channelRepository;
    private final ChannelUpstreamModelUpdateService channelUpstreamModelUpdateService;
    private final I18nService i18nService;

    public ChannelRuntimeOperationsController(ChannelTestService channelTestService,
                                              SystemTaskService systemTaskService,
                                              ChannelRepository channelRepository,
                                              ChannelUpstreamModelUpdateService channelUpstreamModelUpdateService,
                                              I18nService i18nService) {
        this.channelTestService = channelTestService;
        this.systemTaskService = systemTaskService;
        this.channelRepository = channelRepository;
        this.channelUpstreamModelUpdateService = channelUpstreamModelUpdateService;
        this.i18nService = i18nService;
    }

    /** 全量测试只创建可跨节点去重的系统任务。 */
    @GetMapping("/test")
    @RequirePermission("channel.operate")
    public ResponseEntity<Map<String, Object>> testAllChannels() {
        SystemTaskEnqueueResult enqueueResult = systemTaskService.enqueueWithStatus(
                SystemTaskConstants.TYPE_CHANNEL_TEST,
                new ChannelTestPayload("scheduled_all", true));
        return toTaskResponse(enqueueResult, I18nMessageKeys.CHANNEL_TEST_TASK_ACTIVE);
    }

    /** 全量巡检与定时巡检复用 model_update 任务。 */
    @PostMapping("/upstream_updates/detect_all")
    @RequirePermission("channel.operate")
    public ResponseEntity<Map<String, Object>> detectAllUpstreamModelUpdates() {
        SystemTaskEnqueueResult enqueueResult = systemTaskService.enqueueWithStatus(
                SystemTaskConstants.TYPE_MODEL_UPDATE,
                new ModelUpdatePayload(true));
        return toTaskResponse(enqueueResult, I18nMessageKeys.CHANNEL_MODEL_UPDATE_TASK_ACTIVE);
    }

    /** 单渠道巡检立即执行并保存待应用差异。 */
    @PostMapping("/upstream_updates/detect")
    @RequirePermission("channel.operate")
    public Map<String, Object> detectUpstreamModelUpdates(
            @RequestBody ChannelUpstreamModelUpdateRequest request) {
        Integer channelId = request == null ? null : request.getId();
        if (channelId == null || channelId <= 0) {
            return rawFailure(i18nService.translate(I18nMessageKeys.CHANNEL_ID_FORMAT_ERROR));
        }
        return channelRepository.findById(channelId)
                .map(channel -> {
                    try {
                        ChannelUpstreamModelUpdateResult result = channelUpstreamModelUpdateService.checkAndPersist(
                                channel, true, false);
                        Map<String, Object> data = new LinkedHashMap<>();
                        data.put("channel_id", channel.getId());
                        data.put("channel_name", channel.getName());
                        data.put("add_models", result.getAddModels());
                        data.put("remove_models", result.getRemoveModels());
                        data.put("last_check_time", result.getLastCheckTime());
                        data.put("auto_added_models", result.getAutoAddedModels());
                        return rawSuccess(data);
                    } catch (RuntimeException exception) {
                        return rawFailure(exception.getMessage());
                    }
                })
                .orElseGet(() -> rawFailure(i18nService.translate(I18nMessageKeys.CHANNEL_NOT_EXISTS)));
    }

    /** 应用请求只处理显式选择的模型集合。 */
    @PostMapping("/upstream_updates/apply")
    @RequirePermission("channel.write")
    public Map<String, Object> applyUpstreamModelUpdates(
            @RequestBody ChannelUpstreamModelUpdateRequest request) {
        Integer channelId = request == null ? null : request.getId();
        if (channelId == null || channelId <= 0) {
            return rawFailure(i18nService.translate(I18nMessageKeys.CHANNEL_ID_FORMAT_ERROR));
        }
        return channelRepository.findById(channelId)
                .map(channel -> {
                    try {
                        ChannelUpstreamModelApplyResult result = channelUpstreamModelUpdateService.applyChannelChanges(
                                channel,
                                request.getAddModels(),
                                request.getIgnoreModels(),
                                request.getRemoveModels());
                        return rawSuccess(toApplyData(result));
                    } catch (RuntimeException exception) {
                        return rawFailure(exception.getMessage());
                    }
                })
                .orElseGet(() -> rawFailure(i18nService.translate(I18nMessageKeys.CHANNEL_NOT_EXISTS)));
    }

    /** 批量应用逐渠道保留成功与失败摘要。 */
    @PostMapping("/upstream_updates/apply_all")
    @RequirePermission("channel.write")
    public Map<String, Object> applyAllUpstreamModelUpdates() {
        ChannelUpstreamModelApplyAllResult result = channelUpstreamModelUpdateService.applyAllPendingChanges(
                channelRepository.listEnabledChannels());
        List<Map<String, Object>> items = new ArrayList<>();
        for (ChannelUpstreamModelApplyResult item : result.getResults()) {
            items.add(toApplyAllItem(item));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("processed_channels", result.getProcessedChannels());
        data.put("added_models", result.getAddedModels());
        data.put("removed_models", result.getRemovedModels());
        data.put("failed_channel_ids", result.getFailedChannelIds());
        data.put("results", items);
        return rawSuccess(data);
    }

    /** 单渠道测试保持 Go 裸响应和秒单位。 */
    @GetMapping("/test/{id}")
    @RequirePermission("channel.operate")
    public Map<String, Object> testChannel(@PathVariable Integer id,
                                           @RequestParam(name = "model", required = false) String model,
                                           @RequestParam(name = "endpoint_type", required = false) String endpointType,
                                           @RequestParam(name = "stream", defaultValue = "false") boolean stream) {
        ChannelTestOutcome outcome = channelTestService.testChannel(id, model, endpointType, stream);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", outcome.isSuccess());
        body.put("message", outcome.getMessage());
        body.put("time", outcome.getTimeMs() / 1000.0);
        if (outcome.getErrorCode() != null) {
            body.put("error_code", outcome.getErrorCode());
        }
        return body;
    }

    /** 活跃任务返回 409，并携带既有任务身份。 */
    private ResponseEntity<Map<String, Object>> toTaskResponse(SystemTaskEnqueueResult enqueueResult,
                                                               String conflictMessageKey) {
        SystemTask task = enqueueResult.getTask();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("task_id", task.getTaskId());
        data.put("status", task.getStatus());
        Map<String, Object> body = new LinkedHashMap<>();
        if (!enqueueResult.isCreated()) {
            data.put("type", task.getType());
            body.put("success", false);
            body.put("message", i18nService.translate(conflictMessageKey));
            body.put("data", data);
            return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
        }
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return ResponseEntity.ok(body);
    }

    /** 单渠道结果保留剩余待处理集合。 */
    private Map<String, Object> toApplyData(ChannelUpstreamModelApplyResult result) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", result.getChannel().getId());
        data.put("added_models", result.getAddedModels());
        data.put("removed_models", result.getRemovedModels());
        data.put("ignored_models", result.getIgnoredModels());
        data.put("remaining_models", result.getRemainingModels());
        data.put("remaining_remove_models", result.getRemainingRemoveModels());
        data.put("models", result.getChannel().getModels());
        data.put("settings", result.getSettings());
        return data;
    }

    /** 批量摘要避免回传完整渠道对象。 */
    private Map<String, Object> toApplyAllItem(ChannelUpstreamModelApplyResult result) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("channel_id", result.getChannel().getId());
        data.put("channel_name", result.getChannel().getName());
        data.put("added_models", result.getAddedModels());
        data.put("removed_models", result.getRemovedModels());
        data.put("remaining_models", result.getRemainingModels());
        data.put("remaining_remove_models", result.getRemainingRemoveModels());
        return data;
    }

    /** 运维接口沿用 Go 裸响应信封。 */
    private Map<String, Object> rawSuccess(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    /** 缺少具体失败信息时返回通用本地化文案。 */
    private Map<String, Object> rawFailure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank()
                ? i18nService.translate(I18nMessageKeys.COMMON_OPERATION_FAILED) : message);
        return body;
    }
}
