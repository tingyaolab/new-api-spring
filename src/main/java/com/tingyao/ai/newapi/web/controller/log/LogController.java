package com.tingyao.ai.newapi.web.controller.log;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.log.LogCleanupService;
import com.tingyao.ai.newapi.domain.log.LogQueryService;
import com.tingyao.ai.newapi.domain.log.LogSearchRequest;
import com.tingyao.ai.newapi.domain.log.LogStatResult;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.log.TokenLogQueryService;
import com.tingyao.ai.newapi.domain.quota.QuotaDataQueryService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.log.QuotaDataView;
import com.tingyao.ai.newapi.web.dto.log.TokenLogView;
import com.tingyao.ai.newapi.web.dto.log.UsageLogView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/log")
public class LogController {

    private final LogQueryService logQueryService;
    private final LogCleanupService logCleanupService;
    private final TokenLogQueryService tokenLogQueryService;
    private final QuotaDataQueryService quotaDataQueryService;
    private final ChannelAffinityObservationService channelAffinityObservationService;

    public LogController(LogQueryService logQueryService,
                         LogCleanupService logCleanupService,
                         TokenLogQueryService tokenLogQueryService,
                         QuotaDataQueryService quotaDataQueryService,
                         ChannelAffinityObservationService channelAffinityObservationService) {
        this.logQueryService = logQueryService;
        this.logCleanupService = logCleanupService;
        this.tokenLogQueryService = tokenLogQueryService;
        this.quotaDataQueryService = quotaDataQueryService;
        this.channelAffinityObservationService = channelAffinityObservationService;
    }

    @AdminAuth
    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listAdminLogs(
            @RequestParam(name = "p", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "type", required = false) Integer type,
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "token_name", required = false) String tokenName,
            @RequestParam(name = "model_name", required = false) String modelName,
            @RequestParam(name = "channel", required = false) Integer channel,
            @RequestParam(name = "group", required = false) String group,
            @RequestParam(name = "request_id", required = false) String requestId,
            @RequestParam(name = "upstream_request_id", required = false) String upstreamRequestId) {
        // 前端期望 Go 分页结构，不直接返回 MetadataPageResult
        MetadataPageResult<UsageLogView> pageResult = logQueryService.listAdminLogs(buildSearchRequest(
                page, pageSize, type, startTimestamp, endTimestamp, username, tokenName, modelName,
                channel, group, requestId, upstreamRequestId));
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @UserAuth
    @GetMapping({"/self", "/self/"})
    public ApiResponse<Map<String, Object>> listSelfLogs(
            @RequestParam(name = "p", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "type", required = false) Integer type,
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "token_name", required = false) String tokenName,
            @RequestParam(name = "model_name", required = false) String modelName,
            @RequestParam(name = "group", required = false) String group,
            @RequestParam(name = "request_id", required = false) String requestId,
            @RequestParam(name = "upstream_request_id", required = false) String upstreamRequestId) {
        // username/channel 不允许由用户查询透传
        LogSearchRequest request = buildSearchRequest(
                page, pageSize, type, startTimestamp, endTimestamp, null, tokenName, modelName,
                null, group, requestId, upstreamRequestId);
        MetadataPageResult<UsageLogView> pageResult = logQueryService.listUserLogs(requireAuthContext().getUserId(), request);
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @AdminAuth
    @GetMapping("/stat")
    public ApiResponse<LogStatResult> getAdminLogStat(
            @RequestParam(name = "type", required = false) Integer type,
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "token_name", required = false) String tokenName,
            @RequestParam(name = "model_name", required = false) String modelName,
            @RequestParam(name = "channel", required = false) Integer channel,
            @RequestParam(name = "group", required = false) String group) {
        // type 入参保留兼容，服务层统计时固定消费日志
        // rpm/tpm 只统计近 60 秒
        LogSearchRequest request = buildSearchRequest(
                null, null, type, startTimestamp, endTimestamp, username, tokenName, modelName,
                channel, group, null, null);
        return ApiResponse.success(logQueryService.getAdminStat(request), RequestContextHolder.getRequestId());
    }

    @AdminAuth
    @GetMapping("/channel_affinity_usage_cache")
    public ResponseEntity<Map<String, Object>> getChannelAffinityUsageCacheStats(
            @RequestParam(name = "rule_name", required = false) String ruleName,
            @RequestParam(name = "using_group", required = false) String usingGroup,
            @RequestParam(name = "key_fp", required = false) String keyFp) {
        if (ruleName == null || ruleName.isBlank()) {
            // Go usage cache 查询强制要求 rule_name
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(rawFailure("missing param: rule_name"));
        }
        if (keyFp == null || keyFp.isBlank()) {
            // key_hint 仅前端展示，服务端按 key_fp 查询
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(rawFailure("missing param: key_fp"));
        }
        return ResponseEntity.ok(rawSuccess(
                channelAffinityObservationService.getUsageCacheStats(ruleName, usingGroup, keyFp)));
    }

    @UserAuth
    @GetMapping("/self/stat")
    public ApiResponse<LogStatResult> getSelfLogStat(
            @RequestParam(name = "type", required = false) Integer type,
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "token_name", required = false) String tokenName,
            @RequestParam(name = "model_name", required = false) String modelName,
            @RequestParam(name = "channel", required = false) Integer channel,
            @RequestParam(name = "group", required = false) String group) {
        // 自身统计按认证用户名对齐 Go
        // channel 参数保留 Go 兼容
        LogSearchRequest request = buildSearchRequest(
                null, null, type, startTimestamp, endTimestamp, null, tokenName, modelName,
                channel, group, null, null);
        return ApiResponse.success(logQueryService.getUserStat(requireAuthContext().getUsername(), request), RequestContextHolder.getRequestId());
    }

    @AdminAuth
    @GetMapping("/search")
    public Map<String, Object> searchAdminLogs() {
        // Go 已废弃该接口
        return deprecatedSearchResponse();
    }

    @UserAuth
    @GetMapping("/self/search")
    public Map<String, Object> searchSelfLogs() {
        // Go 已废弃该接口
        return deprecatedSearchResponse();
    }

    @RootAuth
    @DeleteMapping({"", "/"})
    public Map<String, Object> deleteHistoryLogs(
            @RequestParam(name = "target_timestamp", required = false) Long targetTimestamp) {
        if (targetTimestamp == null || targetTimestamp <= 0L) {
            return rawFailure("target timestamp is required");
        }
        // Classic frontend compatibility path
        return rawSuccess(logCleanupService.deleteHistoryLogs(targetTimestamp));
    }

    @GetMapping("/token")
    public ApiResponse<List<TokenLogView>> getTokenLogs() {
        // TokenAuthReadOnlyFilter 已写入 token 上下文
        TokenContext tokenContext = requireTokenContext();
        List<TokenLogView> logs = tokenLogQueryService.listRecentLogs(tokenContext.getTokenId());
        return ApiResponse.success(logs, RequestContextHolder.getRequestId());
    }

    @GetMapping("/quota-data")
    public ApiResponse<List<QuotaDataView>> getQuotaData() {
        // Token 视角只查最近用量
        TokenContext tokenContext = requireTokenContext();
        List<QuotaDataView> quotaData = quotaDataQueryService.listRecentByTokenId(tokenContext.getTokenId());
        return ApiResponse.success(quotaData, RequestContextHolder.getRequestId());
    }

    private LogSearchRequest buildSearchRequest(Integer page,
                                                Integer pageSize,
                                                Integer type,
                                                Long startTimestamp,
                                                Long endTimestamp,
                                                String username,
                                                String tokenName,
                                                String modelName,
                                                Integer channel,
                                                String group,
                                                String requestId,
                                                String upstreamRequestId) {
        LogSearchRequest request = new LogSearchRequest();
        request.setPage(page);
        request.setPageSize(pageSize);
        request.setLogType(type);
        request.setStartTimestamp(startTimestamp);
        request.setEndTimestamp(endTimestamp);
        request.setUsername(username);
        request.setTokenName(tokenName);
        request.setModelName(modelName);
        request.setChannelId(channel);
        request.setLogGroup(group);
        request.setRequestId(requestId);
        request.setUpstreamRequestId(upstreamRequestId);
        return request;
    }

    private Map<String, Object> toPageData(MetadataPageResult<UsageLogView> pageResult) {
        // Go pageInfo 字段名为 page_size
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }

    private Map<String, Object> deprecatedSearchResponse() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", "该接口已废弃");
        return body;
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

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        return tokenContext;
    }
}
