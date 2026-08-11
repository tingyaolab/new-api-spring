package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.topup.MockPaymentSessionService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupOrderResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.payment.MockTopupAmountResponse;
import com.tingyao.ai.newapi.web.dto.payment.MockTopupRequest;
import com.tingyao.ai.newapi.web.dto.payment.TopupPaymentRequest;
import com.tingyao.ai.newapi.web.dto.payment.TopupPaymentResponse;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** 提供 Go 默认钱包前端使用的普通支付入口。 */
@RestController
@RequestMapping("/api/user")
public class WalletPaymentController {

    private final TopupOrderService topupOrderService;
    private final EpayTopupService epayTopupService;

    public WalletPaymentController(TopupOrderService topupOrderService,
                                   EpayTopupService epayTopupService) {
        this.topupOrderService = topupOrderService;
        this.epayTopupService = epayTopupService;
    }

    /** 金额预览复用创建订单时的计价服务。 */
    @UserAuth
    @PostMapping("/amount")
    public MockTopupAmountResponse calculateAmount(@Valid @RequestBody MockTopupRequest request) {
        AuthContext authContext = requireAuthContext();
        TopupPricing pricing = epayTopupService.isOnlineTopupEnabled()
                ? epayTopupService.preview(request.getAmount(), authContext.getUserGroup())
                : topupOrderService.previewMockOrder(request.getAmount(), authContext.getUserGroup());
        return new MockTopupAmountResponse("success", pricing.getMoney().toPlainString(),
                RequestContextHolder.getRequestId());
    }

    /** 根据支付方式创建真实网关或本地 Mock 订单。 */
    @UserAuth
    @PostMapping("/pay")
    public TopupPaymentResponse createPayment(@RequestBody(required = false) TopupPaymentRequest request) {
        if (request == null || request.getAmount() == null || request.getAmount() <= 0
                || request.getPaymentMethod() == null || request.getPaymentMethod().isBlank()) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        AuthContext authContext = requireAuthContext();
        if (MockPaymentSessionService.PAYMENT_METHOD.equals(request.getPaymentMethod())) {
            MockTopupOrderResult result = topupOrderService.createMockOrder(
                    authContext.getUserId(), request.getAmount(), authContext.getUserGroup());
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("trade_no", result.getTradeNo());
            fields.put("mock_session_id", result.getMockSessionId());
            return new TopupPaymentResponse("success", fields, "/api/user/topup/mock/checkout",
                    RequestContextHolder.getRequestId());
        }

        EpayPaymentForm form = epayTopupService.createPayment(
                authContext.getUserId(), request.getAmount(), authContext.getUserGroup(),
                request.getPaymentMethod());
        return new TopupPaymentResponse(
                "success", form.getParameters(), form.getUrl(), RequestContextHolder.getRequestId());
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return authContext;
    }
}
