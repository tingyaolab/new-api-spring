package com.tingyao.ai.newapi.web.controller.perf;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.perf.PerfMetricQueryService;
import com.tingyao.ai.newapi.web.dto.perf.PerfMetricsView;
import com.tingyao.ai.newapi.web.dto.perf.PerfSummaryAllView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PerfMetricController {

    private final PerfMetricQueryService perfMetricQueryService;

    public PerfMetricController(PerfMetricQueryService perfMetricQueryService) {
        this.perfMetricQueryService = perfMetricQueryService;
    }

    @GetMapping("/api/perf-metrics/summary")
    public ApiResponse<PerfSummaryAllView> getSummary(@RequestParam(name = "hours", required = false) Integer hours) {
        return ApiResponse.success(perfMetricQueryService.querySummary(hours), RequestContextHolder.getRequestId());
    }

    @GetMapping("/api/perf-metrics")
    public ApiResponse<PerfMetricsView> getMetrics(@RequestParam(name = "model", required = false) String model,
                                                   @RequestParam(name = "group", required = false) String group,
                                                   @RequestParam(name = "hours", required = false) Integer hours) {
        // 明细响应结构对齐 Go QueryResult
        return ApiResponse.success(perfMetricQueryService.queryMetrics(model, group, hours),
                RequestContextHolder.getRequestId());
    }
}
