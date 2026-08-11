package com.tingyao.ai.newapi.web.controller.subscription;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.subscription.admin.SubscriptionAdministrationLogService;
import com.tingyao.ai.newapi.domain.subscription.admin.SubscriptionAdministrationService;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionAdministrationResult;
import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionResetResult;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.converter.subscription.SubscriptionViewConverter;
import com.tingyao.ai.newapi.web.dto.subscription.admin.SubscriptionBindRequest;
import com.tingyao.ai.newapi.web.dto.subscription.admin.SubscriptionOperationView;
import com.tingyao.ai.newapi.web.dto.subscription.admin.SubscriptionResetRequest;
import com.tingyao.ai.newapi.web.dto.subscription.admin.SubscriptionResetView;
import com.tingyao.ai.newapi.web.dto.subscription.admin.UserSubscriptionCreateRequest;
import com.tingyao.ai.newapi.web.dto.subscription.self.SubscriptionRecordView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理员用户订阅维护与手工额度重置接口。 */
@RestController
@AdminAuth
@RequestMapping("/api/subscription/admin")
public class SubscriptionUserAdminController {

    private final SubscriptionAdministrationService subscriptionAdministrationService;
    private final SubscriptionAdministrationLogService subscriptionAdministrationLogService;
    private final SubscriptionViewConverter subscriptionViewConverter;

    public SubscriptionUserAdminController(SubscriptionAdministrationService subscriptionAdministrationService,
                                           SubscriptionAdministrationLogService subscriptionAdministrationLogService,
                                           SubscriptionViewConverter subscriptionViewConverter) {
        this.subscriptionAdministrationService = subscriptionAdministrationService;
        this.subscriptionAdministrationLogService = subscriptionAdministrationLogService;
        this.subscriptionViewConverter = subscriptionViewConverter;
    }

    @PostMapping("/bind")
    public ApiResponse<SubscriptionOperationView> bind(@RequestBody(required = false) SubscriptionBindRequest request) {
        SubscriptionAdministrationResult result = subscriptionAdministrationService.bindSubscription(
                request == null ? null : request.getUserId(),
                request == null ? null : request.getPlanId());
        return operationResponse(result);
    }

    @GetMapping("/users/{id}/subscriptions")
    public ApiResponse<List<SubscriptionRecordView>> listUserSubscriptions(@PathVariable Integer id) {
        // 管理端列表沿用自助接口的订阅包装结构，保持前端类型一致。
        return ApiResponse.success(
                subscriptionViewConverter.toSubscriptionRecords(
                        subscriptionAdministrationService.listUserSubscriptions(id)),
                RequestContextHolder.getRequestId());
    }

    @PostMapping("/users/{id}/subscriptions")
    public ApiResponse<SubscriptionOperationView> createUserSubscription(
            @PathVariable Integer id,
            @RequestBody(required = false) UserSubscriptionCreateRequest request) {
        SubscriptionAdministrationResult result = subscriptionAdministrationService.createUserSubscription(
                id, request == null ? null : request.getPlanId());
        return operationResponse(result);
    }

    @PostMapping("/users/{id}/subscriptions/reset")
    public ApiResponse<SubscriptionResetView> resetUserSubscriptions(@PathVariable Integer id,
                                                                       @RequestBody(required = false) SubscriptionResetRequest request) {
        SubscriptionResetRequest resetRequest = requireResetRequest(request);
        SubscriptionResetResult result = subscriptionAdministrationService.resetUserSubscriptionsByPlan(
                id, resetRequest.getPlanId(), resolveAdvanceResetTime(resetRequest.getAdvanceResetTime()));
        // 事务提交后写用户管理日志，日志失败不能回滚重置结果。
        subscriptionAdministrationLogService.recordQuotaReset(result);
        return ApiResponse.success(toResetView(result), RequestContextHolder.getRequestId());
    }

    @PostMapping("/plans/{id}/subscriptions/reset")
    public ApiResponse<SubscriptionResetView> resetPlanSubscriptions(@PathVariable Integer id,
                                                                       @RequestBody(required = false) SubscriptionResetRequest request) {
        SubscriptionResetRequest resetRequest = requireResetRequest(request);
        SubscriptionResetResult result = subscriptionAdministrationService.resetPlanSubscriptions(
                id, resolveAdvanceResetTime(resetRequest.getAdvanceResetTime()));
        // 批量重置同样按受影响用户分别记录管理日志。
        subscriptionAdministrationLogService.recordQuotaReset(result);
        return ApiResponse.success(toResetView(result), RequestContextHolder.getRequestId());
    }

    @PostMapping("/user_subscriptions/{id}/invalidate")
    public ApiResponse<SubscriptionOperationView> invalidateUserSubscription(@PathVariable Integer id) {
        return operationResponse(subscriptionAdministrationService.invalidateUserSubscription(id));
    }

    @DeleteMapping("/user_subscriptions/{id}")
    public ApiResponse<SubscriptionOperationView> deleteUserSubscription(@PathVariable Integer id) {
        return operationResponse(subscriptionAdministrationService.deleteUserSubscription(id));
    }

    private SubscriptionResetRequest requireResetRequest(SubscriptionResetRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        return request;
    }

    private boolean resolveAdvanceResetTime(Boolean advanceResetTime) {
        // Go 将缺省值归一化为推进下次重置时间。
        return advanceResetTime == null || advanceResetTime;
    }

    private ApiResponse<SubscriptionOperationView> operationResponse(SubscriptionAdministrationResult result) {
        SubscriptionOperationView view = result.getMessage() == null ? null : new SubscriptionOperationView(result.getMessage());
        return ApiResponse.success(view, RequestContextHolder.getRequestId());
    }

    private SubscriptionResetView toResetView(SubscriptionResetResult result) {
        return new SubscriptionResetView(
                result.getPlanId(),
                result.getMatchedCount(),
                result.getResetCount(),
                result.getUserCount(),
                result.isAdvanceResetTime());
    }
}
