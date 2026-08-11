package com.tingyao.ai.newapi.web.controller.subscription;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPaymentService;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionCompletionRequest;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionCompletionView;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员受保护的本地模拟订阅结算入口。 */
@RestController
@AdminAuth
@RequestMapping("/api/subscription/admin")
public class SubscriptionPaymentAdminController {

    private final SubscriptionPaymentService subscriptionPaymentService;

    public SubscriptionPaymentAdminController(SubscriptionPaymentService subscriptionPaymentService) {
        this.subscriptionPaymentService = subscriptionPaymentService;
    }

    @PostMapping("/complete")
    public ApiResponse<SubscriptionCompletionView> completeMockOrder(
            @RequestBody(required = false) SubscriptionCompletionRequest request) {
        String tradeNo = request == null ? null : request.getTradeNo();
        SubscriptionCompletionResult result = subscriptionPaymentService.completeMockOrder(
                tradeNo, requireAdministratorId());
        return ApiResponse.success(new SubscriptionCompletionView(
                result.isAlreadyCompleted(), result.getUserSubscriptionId()), RequestContextHolder.getRequestId());
    }

    private Integer requireAdministratorId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Administrator authentication required");
        }
        return authContext.getUserId();
    }
}
