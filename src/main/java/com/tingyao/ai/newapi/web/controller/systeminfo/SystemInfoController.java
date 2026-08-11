package com.tingyao.ai.newapi.web.controller.systeminfo;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.systeminstance.SystemInstanceService;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RootAuth
@RestController
@RequestMapping("/api/system-info")
public class SystemInfoController {

    private final SystemInstanceService systemInstanceService;

    public SystemInfoController(SystemInstanceService systemInstanceService) {
        this.systemInstanceService = systemInstanceService;
    }

    @GetMapping("/instances")
    public Map<String, Object> listInstances() {
        // 该页面要求无 request_id 响应壳
        return rawSuccess(systemInstanceService.listInstances());
    }

    @DeleteMapping("/stale-instances")
    public Map<String, Object> deleteStaleInstances() {
        // Go 返回 deleted_count 统计
        return rawSuccess(Map.of("deleted_count", systemInstanceService.deleteStaleInstances()));
    }

    @DeleteMapping("/instances/{node_name}")
    public Map<String, Object> deleteStaleInstance(@PathVariable("node_name") String nodeName) {
        try {
            return rawSuccess(Map.of("deleted_count", systemInstanceService.deleteStaleInstance(nodeName)));
        } catch (BusinessException exception) {
            // Go ApiErrorMsg 在该接口仍返回 HTTP 200
            return rawFailure(exception.getMessage());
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
}
