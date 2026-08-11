package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.UserModelQueryService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class DashboardModelController {

    private final UserModelQueryService userModelQueryService;

    public DashboardModelController(UserModelQueryService userModelQueryService) {
        this.userModelQueryService = userModelQueryService;
    }

    @UserAuth
    @GetMapping("/api/models")
    public ApiResponse<Map<Integer, List<String>>> listDashboardModels() {
        return ApiResponse.success(userModelQueryService.listDashboardModels(), RequestContextHolder.getRequestId());
    }
}
