package com.tingyao.ai.newapi.web.controller.ranking;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.ranking.RankingQueryService;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供公开模型用量排行榜。 */
@RestController
public class RankingController {

    private final RankingQueryService rankingQueryService;

    public RankingController(RankingQueryService rankingQueryService) {
        this.rankingQueryService = rankingQueryService;
    }

    @GetMapping("/api/rankings")
    public ApiResponse<RankingsView> getRankings(
            @RequestParam(name = "period", defaultValue = "week") String period) {
        return ApiResponse.success(rankingQueryService.query(period), RequestContextHolder.getRequestId());
    }
}
