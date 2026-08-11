package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.uptime.UptimeKumaService;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeGroupResult;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Uptime Kuma 公开状态入口。 */
@RestController
public class UptimeKumaController {

    private final UptimeKumaService uptimeKumaService;

    public UptimeKumaController(UptimeKumaService uptimeKumaService) {
        this.uptimeKumaService = uptimeKumaService;
    }

    /** 获取全部已配置状态页的聚合结果。 */
    @GetMapping("/api/uptime/status")
    public ApiResponse<List<UptimeGroupResult>> getStatus() {
        return ApiResponse.success(uptimeKumaService.getStatus(), RequestContextHolder.getRequestId());
    }
}
