package com.tingyao.ai.newapi.web.controller.health;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.support.status.FrontendStatusService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final FrontendStatusService frontendStatusService;

    public HealthController(FrontendStatusService frontendStatusService) {
        this.frontendStatusService = frontendStatusService;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.success(frontendStatusService.buildHealthData("UP"), RequestContextHolder.getRequestId());
    }

    @GetMapping("/api/status")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.success(frontendStatusService.buildFrontendStatusData(), RequestContextHolder.getRequestId());
    }

    @GetMapping("/api/setup")
    public ApiResponse<Map<String, Object>> setup() {
        return ApiResponse.success(frontendStatusService.buildSetupData(), RequestContextHolder.getRequestId());
    }
}
