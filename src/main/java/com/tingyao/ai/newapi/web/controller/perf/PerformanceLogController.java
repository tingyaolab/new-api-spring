package com.tingyao.ai.newapi.web.controller.perf;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.perf.logfile.LogFileManagementService;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.dto.perf.LogFileCleanupResultView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RootAuth
@RestController
public class PerformanceLogController {

    private final LogFileManagementService logFileManagementService;

    public PerformanceLogController(LogFileManagementService logFileManagementService) {
        this.logFileManagementService = logFileManagementService;
    }

    @GetMapping("/api/performance/logs")
    public Map<String, Object> listLogFiles() {
        // Go 原始响应结构
        return rawSuccess(logFileManagementService.listLogFiles());
    }

    @DeleteMapping("/api/performance/logs")
    public Map<String, Object> cleanupLogFiles(@RequestParam(name = "mode", required = false) String mode,
                                               @RequestParam(name = "value", required = false) Integer value) {
        try {
            LogFileCleanupResultView result = logFileManagementService.cleanupLogFiles(mode, value);
            if (!result.getFailedFiles().isEmpty()) {
                // 部分失败仍返回统计数据
                int attemptedCount = result.getDeletedCount() + result.getFailedFiles().size();
                return rawFailure("部分文件删除失败（" + result.getFailedFiles().size() + "/" + attemptedCount + "）", result);
            }
            return rawSuccess(result);
        } catch (BusinessException exception) {
            // Go validation failures also return HTTP 200
            return rawFailure(exception.getMessage(), null);
        }
    }

    private Map<String, Object> rawSuccess(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    private Map<String, Object> rawFailure(String message, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank() ? "operation failed" : message);
        if (data != null) {
            body.put("data", data);
        }
        return body;
    }
}
