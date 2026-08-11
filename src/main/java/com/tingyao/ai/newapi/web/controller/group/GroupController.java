package com.tingyao.ai.newapi.web.controller.group;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@AdminAuth
@RequestMapping("/api/group")
public class GroupController {

    private final BillingRatioService billingRatioService;

    public GroupController(BillingRatioService billingRatioService) {
        this.billingRatioService = billingRatioService;
    }

    /** 管理端分组来源于 GroupRatio 配置的键集合。 */
    @GetMapping({"", "/"})
    public ApiResponse<List<String>> listGroups() {
        return ApiResponse.success(billingRatioService.listConfiguredGroups(), RequestContextHolder.getRequestId());
    }
}
