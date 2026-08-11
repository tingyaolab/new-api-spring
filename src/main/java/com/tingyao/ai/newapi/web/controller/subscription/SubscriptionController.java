package com.tingyao.ai.newapi.web.controller.subscription;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingPreference;
import com.tingyao.ai.newapi.domain.subscription.plan.SubscriptionPlanQueryService;
import com.tingyao.ai.newapi.domain.subscription.payment.SubscriptionPaymentService;
import com.tingyao.ai.newapi.domain.subscription.payment.epay.EpaySubscriptionService;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.subscription.payment.model.MockSubscriptionOrderResult;
import com.tingyao.ai.newapi.domain.subscription.self.SubscriptionSelfResult;
import com.tingyao.ai.newapi.domain.subscription.self.SubscriptionSelfService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.converter.subscription.SubscriptionViewConverter;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanRecordView;
import com.tingyao.ai.newapi.web.dto.subscription.plan.MockSubscriptionOrderView;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPayRequest;
import com.tingyao.ai.newapi.web.dto.subscription.plan.EpaySubscriptionPayRequest;
import com.tingyao.ai.newapi.web.dto.payment.TopupPaymentResponse;
import com.tingyao.ai.newapi.web.dto.subscription.self.BillingPreferenceRequest;
import com.tingyao.ai.newapi.web.dto.subscription.self.BillingPreferenceView;
import com.tingyao.ai.newapi.web.dto.subscription.self.SubscriptionSelfView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 用户可见的套餐与本人订阅接口。 */
@RestController
@UserAuth
@RequestMapping("/api/subscription")
public class SubscriptionController {

    private final SubscriptionPlanQueryService subscriptionPlanQueryService;
    private final SubscriptionSelfService subscriptionSelfService;
    private final SubscriptionPaymentService subscriptionPaymentService;
    private final EpaySubscriptionService epaySubscriptionService;
    private final SubscriptionViewConverter subscriptionViewConverter;

    public SubscriptionController(SubscriptionPlanQueryService subscriptionPlanQueryService,
                                  SubscriptionSelfService subscriptionSelfService,
                                  SubscriptionPaymentService subscriptionPaymentService,
                                  EpaySubscriptionService epaySubscriptionService,
                                  SubscriptionViewConverter subscriptionViewConverter) {
        this.subscriptionPlanQueryService = subscriptionPlanQueryService;
        this.subscriptionSelfService = subscriptionSelfService;
        this.subscriptionPaymentService = subscriptionPaymentService;
        this.epaySubscriptionService = epaySubscriptionService;
        this.subscriptionViewConverter = subscriptionViewConverter;
    }

    /** 创建与 Go 前端动态表单协议兼容的 Epay 订阅订单。 */
    @PostMapping("/epay/pay")
    public TopupPaymentResponse createEpayOrder(
            @RequestBody(required = false) EpaySubscriptionPayRequest request) {
        Integer planId = request == null ? null : request.getPlanId();
        String paymentMethod = request == null ? null : request.getPaymentMethod();
        EpayPaymentForm form = epaySubscriptionService.createPayment(
                requireUserId(), planId, paymentMethod);
        return new TopupPaymentResponse(
                "success", form.getParameters(), form.getUrl(), RequestContextHolder.getRequestId());
    }

    @PostMapping("/mock")
    public ApiResponse<MockSubscriptionOrderView> createMockOrder(
            @RequestBody(required = false) SubscriptionPayRequest request) {
        Integer planId = request == null ? null : request.getPlanId();
        MockSubscriptionOrderResult result = subscriptionPaymentService.createMockOrder(requireUserId(), planId);
        MockSubscriptionOrderView view = new MockSubscriptionOrderView(
                result.getTradeNo(), result.getMockSessionId(), result.getStatus(), result.getMoney());
        return ApiResponse.success(view, RequestContextHolder.getRequestId());
    }

    @PostMapping("/balance/pay")
    public ApiResponse<Void> purchaseWithBalance(
            @RequestBody(required = false) SubscriptionPayRequest request) {
        Integer planId = request == null ? null : request.getPlanId();
        subscriptionPaymentService.purchaseWithBalance(requireUserId(), planId);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @GetMapping("/plans")
    public ApiResponse<List<SubscriptionPlanRecordView>> listPlans() {
        return ApiResponse.success(
                subscriptionViewConverter.toPlanRecords(subscriptionPlanQueryService.listPublicPlans()),
                RequestContextHolder.getRequestId());
    }

    @GetMapping("/self")
    public ApiResponse<SubscriptionSelfView> getSelf() {
        SubscriptionSelfResult result = subscriptionSelfService.getSelf(requireUserId());
        return ApiResponse.success(subscriptionViewConverter.toSelfView(result), RequestContextHolder.getRequestId());
    }

    @PutMapping("/self/preference")
    public ApiResponse<BillingPreferenceView> updatePreference(@RequestBody(required = false) BillingPreferenceRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "参数错误");
        }
        BillingFundingPreference preference = subscriptionSelfService.updatePreference(
                requireUserId(), request.getBillingPreference());
        return ApiResponse.success(
                new BillingPreferenceView(preference.getValue()), RequestContextHolder.getRequestId());
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext.getUserId();
    }
}
