package com.tingyao.ai.newapi.web.controller.channel;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.channel.ChannelCommandService;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityRepairResult;
import com.tingyao.ai.newapi.domain.channel.ChannelKeyQueryService;
import com.tingyao.ai.newapi.domain.channel.ChannelQueryService;
import com.tingyao.ai.newapi.domain.channel.ChannelSearchCriteria;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelModelFetchService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyManageResult;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.RequirePermission;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.annotation.SecureVerificationRequired;
import com.tingyao.ai.newapi.web.dto.channel.ChannelBatchDeleteRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelBatchStatusRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelBatchTagRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelCreateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelModelFetchRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelStatusRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelTagRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelTagUpdateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelUpdateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelView;
import com.tingyao.ai.newapi.web.dto.channel.MultiKeyManageRequest;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
@RestController
@AdminAuth
@RequestMapping("/api/channel")
public class ChannelController {

    private final ChannelQueryService channelQueryService;
    private final ChannelKeyQueryService channelKeyQueryService;
    private final ChannelCommandService channelCommandService;
    private final RetryDecisionService retryDecisionService;
    private final ChannelModelFetchService channelModelFetchService;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final AuthzService authzService;

    public ChannelController(ChannelQueryService channelQueryService,
                             ChannelKeyQueryService channelKeyQueryService,
                             ChannelCommandService channelCommandService,
                             RetryDecisionService retryDecisionService,
                             ChannelModelFetchService channelModelFetchService,
                             ChannelKeyRuntimeService channelKeyRuntimeService,
                             AuthzService authzService) {
        this.channelQueryService = channelQueryService;
        this.channelKeyQueryService = channelKeyQueryService;
        this.channelCommandService = channelCommandService;
        this.retryDecisionService = retryDecisionService;
        this.channelModelFetchService = channelModelFetchService;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.authzService = authzService;
    }

    /** 分页结果同时返回类型计数。 */
    @GetMapping({"", "/"})
    @RequirePermission("channel.read")
    public ApiResponse<Map<String, Object>> listChannels(@RequestParam(name = "p", defaultValue = "1") int page,
                                                         @RequestParam(name = "page_size", defaultValue = "10") int pageSize,
                                                         @RequestParam(name = "id_sort", defaultValue = "false") boolean idSort,
                                                         @RequestParam(name = "sort_by", required = false) String sortBy,
                                                         @RequestParam(name = "sort_order", required = false) String sortOrder,
                                                         @RequestParam(name = "group", required = false) String group,
                                                         @RequestParam(name = "status", required = false) String status,
                                                         @RequestParam(name = "type", defaultValue = "-1") Integer type) {
        ChannelSearchCriteria criteria = channelQueryService.buildCriteria(
                null,
                null,
                group,
                status,
                type,
                idSort,
                sortBy,
                sortOrder
        );
        MetadataPageResult<ChannelView> pageResult = channelQueryService.listChannels(criteria, page, pageSize);
        Map<String, Object> data = toPageData(pageResult);
        data.put("type_counts", channelQueryService.getTypeCounts());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    /** 仅 Root 在完成短时安全验证后可读取渠道原始密钥。 */
    @PostMapping("/{id}/key")
    @RootAuth
    @SecureVerificationRequired
    public ApiResponse<Map<String, String>> getChannelKey(@PathVariable Integer id) {
        return ApiResponse.success(
                Map.of("key", channelKeyQueryService.getRawKey(id)),
                RequestContextHolder.getRequestId()
        );
    }

    /** 搜索条件与列表分页结构保持一致。 */
    @GetMapping("/search")
    @RequirePermission("channel.read")
    public ApiResponse<Map<String, Object>> searchChannels(@RequestParam(name = "keyword", required = false) String keyword,
                                                           @RequestParam(name = "model", required = false) String model,
                                                           @RequestParam(name = "group", required = false) String group,
                                                           @RequestParam(name = "status", required = false) String status,
                                                           @RequestParam(name = "type", defaultValue = "-1") Integer type,
                                                           @RequestParam(name = "id_sort", defaultValue = "false") boolean idSort,
                                                           @RequestParam(name = "sort_by", required = false) String sortBy,
                                                           @RequestParam(name = "sort_order", required = false) String sortOrder,
                                                           @RequestParam(name = "p", defaultValue = "1") int page,
                                                           @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        ChannelSearchCriteria criteria = channelQueryService.buildCriteria(
                keyword,
                model,
                group,
                status,
                type,
                idSort,
                sortBy,
                sortOrder
        );
        MetadataPageResult<ChannelView> pageResult = channelQueryService.listChannels(criteria, page, pageSize);
        Map<String, Object> data = toPageData(pageResult);
        data.put("type_counts", channelQueryService.getTypeCounts());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    /** 运维能力由当前重试配置派生。 */
    @GetMapping("/ops")
    @RequirePermission("channel.read")
    public ApiResponse<Map<String, Object>> getChannelOps() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("retry_times", retryDecisionService.getMaxRetryTimes());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    /** 返回管理端已知模型元数据。 */
    @GetMapping("/models")
    @RequirePermission("channel.read")
    public ApiResponse<List<OpenAiModelView>> listKnownModels() {
        return ApiResponse.success(channelQueryService.listKnownModels(), RequestContextHolder.getRequestId());
    }

    /** 启用模型列表来自渠道能力缓存。 */
    @GetMapping("/models_enabled")
    @RequirePermission("channel.read")
    public ApiResponse<List<String>> listEnabledModels() {
        return ApiResponse.success(channelQueryService.listEnabledModels(), RequestContextHolder.getRequestId());
    }

    /** 读取已持久化的单渠道模型。 */
    @GetMapping("/fetch_models/{id}")
    @RequirePermission("channel.operate")
    public Map<String, Object> fetchUpstreamModels(@PathVariable Integer id) {
        try {
            // 前端直接消费 Go 风格裸响应，不能包 ApiResponse
            return rawSuccess(channelModelFetchService.fetchPersistedChannelModels(id));
        } catch (RuntimeException exception) {
            return rawFailure("获取模型列表失败: " + exception.getMessage());
        }
    }

    /** 上游模型探测按渠道类型保留 Go 状态码。 */
    @PostMapping("/fetch_models")
    @RequirePermission("channel.sensitive_write")
    public ResponseEntity<Map<String, Object>> fetchModels(@RequestBody(required = false) ChannelModelFetchRequest request) {
        if (request == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(rawFailure("Invalid request"));
        }
        try {
            List<String> models = channelModelFetchService.fetchProbeModels(
                    request.getType(),
                    request.getKey(),
                    request.getBaseUrl());
            return ResponseEntity.ok(rawSuccess(models));
        } catch (RuntimeException exception) {
            // Go 对 Ollama/Gemini 返回 200 + success=false，默认分支返回 500
            String message = buildProbeModelFailureMessage(request.getType(), exception);
            HttpStatus status = isSpecialProbeType(request.getType()) ? HttpStatus.OK : HttpStatus.INTERNAL_SERVER_ERROR;
            return ResponseEntity.status(status).body(rawFailure(message));
        }
    }

    /** 查询单个渠道的管理视图。 */
    @GetMapping("/{id}")
    @RequirePermission("channel.read")
    public ApiResponse<ChannelView> getChannel(@PathVariable Integer id) {
        return ApiResponse.success(channelQueryService.getChannel(id), RequestContextHolder.getRequestId());
    }

    /** 创建成功仅返回新渠道 ID。 */
    @PostMapping({"", "/"})
    @RequirePermission("channel.sensitive_write")
    public ApiResponse<Integer> createChannel(@RequestBody ChannelCreateRequest request) {
        return ApiResponse.success(channelCommandService.createChannels(request), RequestContextHolder.getRequestId());
    }

    @PostMapping("/copy/{id}")
    @RequirePermission("channel.sensitive_write")
    public Map<String, Object> copyChannel(@PathVariable Integer id,
                                           @RequestParam(name = "suffix", required = false) String suffix,
                                           @RequestParam(name = "reset_balance", defaultValue = "true") boolean resetBalance) {
        Integer copiedChannelId = channelCommandService.copyChannel(id, suffix, resetBalance);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", copiedChannelId);
        return rawSuccess(data);
    }

    @PostMapping("/fix")
    @RequirePermission("channel.operate")
    public Map<String, Object> repairChannelAbilities() {
        ChannelAbilityRepairResult result = channelCommandService.repairAllChannelAbilities();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("success", result.getSuccess());
        data.put("fails", result.getFails());
        return rawSuccess(data);
    }

    /** 更新请求由命令服务完成字段校验。 */
    @PutMapping("/")
    @RequirePermission("channel.write")
    public ApiResponse<ChannelView> updateChannel(@RequestBody ChannelUpdateRequest request) {
        return ApiResponse.success(channelCommandService.updateChannel(request), RequestContextHolder.getRequestId());
    }

    /** 单渠道状态切换刷新运行时能力。 */
    @PostMapping("/{id}/status")
    @RequirePermission("channel.operate")
    public ApiResponse<Boolean> updateChannelStatus(@PathVariable Integer id,
                                                    @RequestBody ChannelStatusRequest request) {
        return ApiResponse.success(
                channelCommandService.updateChannelStatus(id, request == null ? null : request.getStatus()),
                RequestContextHolder.getRequestId()
        );
    }

    /** 批量状态操作沿用同一状态语义。 */
    @PostMapping("/status/batch")
    @RequirePermission("channel.operate")
    public ApiResponse<Integer> batchUpdateChannelStatus(@RequestBody ChannelBatchStatusRequest request) {
        return ApiResponse.success(
                channelCommandService.batchUpdateChannelStatus(
                        request == null ? null : request.getIds(),
                        request == null ? null : request.getStatus()
                ),
                RequestContextHolder.getRequestId()
        );
    }

    /** 标签启用按 Go 的批量命令执行。 */
    @PostMapping("/tag/enabled")
    @RequirePermission("channel.operate")
    public ApiResponse<Void> enableTagChannels(@RequestBody ChannelTagRequest request) {
        channelCommandService.updateChannelsStatusByTag(request == null ? null : request.getTag(), true);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    /** 标签禁用按 Go 的批量命令执行。 */
    @PostMapping("/tag/disabled")
    @RequirePermission("channel.operate")
    public ApiResponse<Void> disableTagChannels(@RequestBody ChannelTagRequest request) {
        channelCommandService.updateChannelsStatusByTag(request == null ? null : request.getTag(), false);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    /** 批量标签更新保持输入顺序。 */
    @PostMapping("/batch/tag")
    @RequirePermission("channel.write")
    public ApiResponse<Integer> batchSetChannelTag(@RequestBody ChannelBatchTagRequest request) {
        return ApiResponse.success(
                channelCommandService.updateChannelsTag(
                        request == null ? null : request.getIds(),
                        request == null ? null : request.getTag()),
                RequestContextHolder.getRequestId()
        );
    }

    @PutMapping("/tag")
    @RequirePermission("channel.write")
    public ApiResponse<Integer> updateChannelTag(@RequestBody ChannelTagUpdateRequest request) {
        return ApiResponse.success(
                channelCommandService.updateChannelsTag(
                        request == null || request.getId() == null ? null : List.of(request.getId()),
                        request == null ? null : request.getTag()),
                RequestContextHolder.getRequestId());
    }

    /** 多密钥删除操作追加敏感写权限。 */
    @PostMapping("/multi_key/manage")
    @RequirePermission("channel.operate")
    public Map<String, Object> manageMultiKeys(@RequestBody(required = false) MultiKeyManageRequest request) {
        if (request == null) {
            return rawFailure("Invalid request");
        }
        ensureSensitiveMultiKeyPermission(request.getAction());
        ChannelMultiKeyManageResult result = channelKeyRuntimeService.manage(
                request.getChannelId(),
                request.getAction(),
                request.getKeyIndex(),
                request.getPage(),
                request.getPageSize(),
                request.getStatus());
        if (!result.isSuccess()) {
            return rawFailure(result.getMessage());
        }
        if (result.getStatusPage() != null) {
            return rawSuccess(result.getStatusPage());
        }
        if (result.getDeletedCount() != null) {
            Map<String, Object> body = rawSuccess(result.getDeletedCount());
            body.put("message", result.getMessage());
            return body;
        }
        Map<String, Object> body = rawSuccess(null);
        body.put("message", result.getMessage());
        return body;
    }

    @GetMapping("/tag/models")
    @RequirePermission("channel.read")
    public ApiResponse<String> getTagModels(@RequestParam(name = "tag", required = false) String tag) {
        return ApiResponse.success(channelQueryService.getTagModels(tag), RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}")
    @RequirePermission("channel.sensitive_write")
    public ApiResponse<Void> deleteChannel(@PathVariable Integer id) {
        channelCommandService.deleteChannel(id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PostMapping("/batch")
    @RequirePermission("channel.sensitive_write")
    public ApiResponse<Integer> batchDeleteChannels(@RequestBody ChannelBatchDeleteRequest request) {
        return ApiResponse.success(
                channelCommandService.batchDeleteChannels(request == null ? null : request.getIds()),
                RequestContextHolder.getRequestId()
        );
    }

    /** 清理范围仅包含已禁用渠道。 */
    @DeleteMapping("/disabled")
    @RequirePermission("channel.sensitive_write")
    public ApiResponse<Integer> deleteDisabledChannels() {
        return ApiResponse.success(channelCommandService.deleteDisabledChannels(), RequestContextHolder.getRequestId());
    }

    private Map<String, Object> toPageData(MetadataPageResult<ChannelView> pageResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }

    private Map<String, Object> rawSuccess(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    private Map<String, Object> rawFailure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank() ? "operation failed" : message);
        return body;
    }

    private void ensureSensitiveMultiKeyPermission(String action) {
        if (!"delete_key".equals(action) && !"delete_disabled_keys".equals(action)) {
            return;
        }
        if (!authzService.can(AuthContextHolder.get(), "channel.sensitive_write")) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Permission denied");
        }
    }

    private String buildProbeModelFailureMessage(Integer type, RuntimeException exception) {
        String message = exception.getMessage();
        if (Integer.valueOf(4).equals(type)) {
            return "获取Ollama模型失败: " + message;
        }
        if (Integer.valueOf(24).equals(type)) {
            return "获取Gemini模型失败: " + message;
        }
        // 默认分支非 2xx 时 Go 固定返回此错误文案
        if (message != null && message.startsWith("Upstream models request failed")) {
            return "Failed to fetch models";
        }
        return message;
    }

    private boolean isSpecialProbeType(Integer type) {
        return Integer.valueOf(4).equals(type) || Integer.valueOf(24).equals(type);
    }
}
