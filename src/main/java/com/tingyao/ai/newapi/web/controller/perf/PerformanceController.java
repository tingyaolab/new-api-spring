package com.tingyao.ai.newapi.web.controller.perf;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.perf.management.PerformanceManagementService;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RootAuth
@RestController
public class PerformanceController {

    private final PerformanceManagementService performanceManagementService;

    public PerformanceController(PerformanceManagementService performanceManagementService) {
        this.performanceManagementService = performanceManagementService;
    }

    @GetMapping("/api/performance/stats")
    public Map<String, Object> getStats() {
        // Go 原始响应结构，不带 request_id
        return rawSuccess("", performanceManagementService.getStats());
    }

    @DeleteMapping("/api/performance/disk_cache")
    public ResponseEntity<Map<String, Object>> clearDiskCache() {
        try {
            performanceManagementService.clearDiskCache();
            return ResponseEntity.ok(rawSuccess("不活跃的磁盘缓存已清理", null));
        } catch (BusinessException exception) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(rawFailure(exception.getMessage()));
        }
    }

    @PostMapping("/api/performance/reset_stats")
    public Map<String, Object> resetStats() {
        performanceManagementService.resetStats();
        return rawSuccess("统计信息已重置", null);
    }

    @PostMapping("/api/performance/gc")
    public Map<String, Object> forceGc() {
        // Go action 接口只返回消息
        performanceManagementService.forceGc();
        return rawSuccess("GC 已执行", null);
    }

    private Map<String, Object> rawSuccess(String message, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", message);
        if (data != null) {
            body.put("data", data);
        }
        return body;
    }

    private Map<String, Object> rawFailure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank() ? "operation failed" : message);
        return body;
    }
}
