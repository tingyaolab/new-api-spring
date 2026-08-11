package com.tingyao.ai.newapi.web.controller.data;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.quota.QuotaDataQueryService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

@RestController
public class QuotaDataController {

    private final QuotaDataQueryService quotaDataQueryService;

    public QuotaDataController(QuotaDataQueryService quotaDataQueryService) {
        this.quotaDataQueryService = quotaDataQueryService;
    }

    @AdminAuth
    @GetMapping({"/api/data", "/api/data/"})
    public Map<String, Object> listAllQuotaData(
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "username", required = false) String username) {
        // 管理端模型维度趋势
        return executeRaw(() -> quotaDataQueryService.listAllQuotaData(startTimestamp, endTimestamp, username));
    }

    @AdminAuth
    @GetMapping("/api/data/users")
    public Map<String, Object> listQuotaDataGroupByUser(
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp) {
        // 管理端用户维度趋势
        return executeRaw(() -> quotaDataQueryService.listQuotaDataGroupByUser(startTimestamp, endTimestamp));
    }

    @UserAuth
    @GetMapping({"/api/data/self", "/api/data/self/"})
    public Map<String, Object> listSelfQuotaData(
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp) {
        // 用户只能查自身趋势
        return executeRaw(() -> quotaDataQueryService.listSelfQuotaData(requireAuthContext().getUserId(), startTimestamp, endTimestamp));
    }

    @AdminAuth
    @GetMapping("/api/data/flow")
    public Map<String, Object> listFlowQuotaData(
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp,
            @RequestParam(name = "username", required = false) String username) {
        AuthContext authContext = requireAuthContext();
        // 角色决定 flow 可见维度
        return executeRaw(() -> quotaDataQueryService.listFlowQuotaData(
                startTimestamp, endTimestamp, username, authContext.getUserId(), authContext.getRole()));
    }

    @UserAuth
    @GetMapping("/api/data/flow/self")
    public Map<String, Object> listSelfFlowQuotaData(
            @RequestParam(name = "start_timestamp", required = false) Long startTimestamp,
            @RequestParam(name = "end_timestamp", required = false) Long endTimestamp) {
        // 自身 flow 固定普通用户视图
        return executeRaw(() -> quotaDataQueryService.listSelfFlowQuotaData(requireAuthContext().getUserId(), startTimestamp, endTimestamp));
    }

    private Map<String, Object> executeRaw(Supplier<Object> action) {
        try {
            return rawSuccess(action.get());
        } catch (BusinessException exception) {
            // Go data endpoints return HTTP 200 for parameter failures.
            if (exception.getErrorCode() == ErrorCode.INVALID_ARGUMENT) {
                return rawFailure(exception.getMessage());
            }
            throw exception;
        }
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
}
