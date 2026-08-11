package com.tingyao.ai.newapi.web.controller.subscription;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.subscription.plan.SubscriptionPlanManagementService;
import com.tingyao.ai.newapi.domain.subscription.plan.SubscriptionPlanQueryService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.converter.subscription.SubscriptionViewConverter;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanRecordView;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanStatusRequest;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanUpsertRequest;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理员套餐维护接口。 */
@RestController
@AdminAuth
@RequestMapping("/api/subscription/admin/plans")
public class SubscriptionAdminController {

    private final SubscriptionPlanQueryService subscriptionPlanQueryService;
    private final SubscriptionPlanManagementService subscriptionPlanManagementService;
    private final SubscriptionViewConverter subscriptionViewConverter;

    public SubscriptionAdminController(SubscriptionPlanQueryService subscriptionPlanQueryService,
                                       SubscriptionPlanManagementService subscriptionPlanManagementService,
                                       SubscriptionViewConverter subscriptionViewConverter) {
        this.subscriptionPlanQueryService = subscriptionPlanQueryService;
        this.subscriptionPlanManagementService = subscriptionPlanManagementService;
        this.subscriptionViewConverter = subscriptionViewConverter;
    }

    @GetMapping({"", "/"})
    public ApiResponse<List<SubscriptionPlanRecordView>> listPlans() {
        return ApiResponse.success(
                subscriptionViewConverter.toPlanRecords(subscriptionPlanQueryService.listAllPlans()),
                RequestContextHolder.getRequestId());
    }

    @PostMapping({"", "/"})
    public ApiResponse<SubscriptionPlanView> create(@RequestBody(required = false) SubscriptionPlanUpsertRequest request) {
        SubscriptionPlanEntity plan = subscriptionPlanManagementService.create(
                subscriptionViewConverter.toPlanEntity(requirePlanRequest(request)));
        // Go 创建接口直接返回套餐对象，不包裹 plan 字段。
        return ApiResponse.success(subscriptionViewConverter.toPlanView(plan), RequestContextHolder.getRequestId());
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Integer id,
                                    @RequestBody(required = false) SubscriptionPlanUpsertRequest request) {
        subscriptionPlanManagementService.update(
                id, subscriptionViewConverter.toPlanEntity(requirePlanRequest(request)));
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PatchMapping("/{id}")
    public ApiResponse<Void> updateStatus(@PathVariable Integer id,
                                          @RequestBody(required = false) SubscriptionPlanStatusRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        subscriptionPlanManagementService.updateStatus(id, request.getEnabled());
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanPayload requirePlanRequest(
            SubscriptionPlanUpsertRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        // 缺少 plan 时按 Go 的零值结构继续校验，最终返回标题为空。
        return request.getPlan();
    }
}
