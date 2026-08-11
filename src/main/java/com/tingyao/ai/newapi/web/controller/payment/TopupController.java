package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionRedeemService;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionUserLockService;
import com.tingyao.ai.newapi.domain.payment.topup.MockTopupInfoService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderQueryService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupCheckout;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupInfo;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupOrderResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupCompletionResult;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderSummary;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.payment.MockTopupOrderView;
import com.tingyao.ai.newapi.web.dto.payment.MockTopupPreviewView;
import com.tingyao.ai.newapi.web.dto.payment.MockTopupRequest;
import com.tingyao.ai.newapi.web.dto.payment.TopupCompletionRequest;
import com.tingyao.ai.newapi.web.dto.payment.TopupCompletionView;
import com.tingyao.ai.newapi.web.dto.payment.TopupOrderView;
import com.tingyao.ai.newapi.web.dto.redemption.RedemptionRedeemRequest;
import com.tingyao.ai.newapi.web.view.payment.MockTopupCheckoutPageRenderer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 充值信息、本地模拟充值及管理员补单接口。 */
@RestController
@RequestMapping("/api/user/topup")
public class TopupController {

    private final TopupOrderService topupOrderService;
    private final TopupOrderQueryService topupOrderQueryService;
    private final MockTopupInfoService mockTopupInfoService;
    private final PaymentComplianceService paymentComplianceService;
    private final RedemptionUserLockService redemptionUserLockService;
    private final RedemptionRedeemService redemptionRedeemService;
    private final MockTopupCheckoutPageRenderer mockTopupCheckoutPageRenderer;
    private final ClientIpResolver clientIpResolver;

    public TopupController(TopupOrderService topupOrderService,
                           TopupOrderQueryService topupOrderQueryService,
                           MockTopupInfoService mockTopupInfoService,
                           PaymentComplianceService paymentComplianceService,
                           RedemptionUserLockService redemptionUserLockService,
                           RedemptionRedeemService redemptionRedeemService,
                           MockTopupCheckoutPageRenderer mockTopupCheckoutPageRenderer,
                           ClientIpResolver clientIpResolver) {
        this.topupOrderService = topupOrderService;
        this.topupOrderQueryService = topupOrderQueryService;
        this.mockTopupInfoService = mockTopupInfoService;
        this.paymentComplianceService = paymentComplianceService;
        this.redemptionUserLockService = redemptionUserLockService;
        this.redemptionRedeemService = redemptionRedeemService;
        this.mockTopupCheckoutPageRenderer = mockTopupCheckoutPageRenderer;
        this.clientIpResolver = clientIpResolver;
    }

    /**
     * 返回与 Go 钱包字段兼容的支付配置。
     * Epay 配置完整时优先展示真实支付方式。
     */
    @UserAuth
    @GetMapping("/info")
    public ApiResponse<MockTopupInfo> getMockTopupInfo() {
        return ApiResponse.success(mockTopupInfoService.getInfo(), RequestContextHolder.getRequestId());
    }

    /**
     * 动态表单跳转到只读本地结账页。
     * 该入口不执行任何状态或额度变更。
     */
    @UserAuth
    @PostMapping(value = "/mock/checkout", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> openMockCheckout(@RequestParam("trade_no") String tradeNo,
                                                    @RequestParam("mock_session_id") String mockSessionId) {
        MockTopupCheckout checkout = topupOrderService.openMockCheckout(
                requireAuthContext().getUserId(), tradeNo, mockSessionId);
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(mockTopupCheckoutPageRenderer.render(checkout));
    }

    @UserAuth
    @PostMapping("/mock/preview")
    public ApiResponse<MockTopupPreviewView> previewMockOrder(@Valid @RequestBody MockTopupRequest request) {
        AuthContext authContext = requireAuthContext();
        TopupPricing pricing = topupOrderService.previewMockOrder(request.getAmount(), authContext.getUserGroup());
        MockTopupPreviewView view = new MockTopupPreviewView(
                request.getAmount(), pricing.getNormalizedAmount(), pricing.getMoney());
        return ApiResponse.success(view, RequestContextHolder.getRequestId());
    }

    @UserAuth
    @PostMapping("/mock")
    public ApiResponse<MockTopupOrderView> createMockOrder(@Valid @RequestBody MockTopupRequest request) {
        AuthContext authContext = requireAuthContext();
        MockTopupOrderResult result = topupOrderService.createMockOrder(
                authContext.getUserId(), request.getAmount(), authContext.getUserGroup());
        return ApiResponse.success(new MockTopupOrderView(
                result.getTradeNo(), result.getMockSessionId(), result.getStatus(), result.getMoney()),
                RequestContextHolder.getRequestId());
    }

    /** 使用兑换码为当前用户调整额度，保留 Go 的用户级非阻塞锁语义。 */
    @UserAuth
    @PostMapping({"", "/"})
    public ApiResponse<Integer> redeem(@RequestBody RedemptionRedeemRequest request) {
        AuthContext authContext = requireAuthContext();
        paymentComplianceService.requireConfirmed();
        Integer userId = authContext.getUserId();
        if (!redemptionUserLockService.tryAcquire(userId)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Top-up is processing, please try again later");
        }
        try {
            int quota = redemptionRedeemService.redeem(request == null ? null : request.getKey(), userId);
            return ApiResponse.success(quota, RequestContextHolder.getRequestId());
        } finally {
            redemptionUserLockService.release(userId);
        }
    }

    @UserAuth
    @GetMapping({"/self", "/self/"})
    public ApiResponse<Map<String, Object>> listSelf(@RequestParam(name = "keyword", required = false) String keyword,
                                                      @RequestParam(name = "p", required = false) Integer page,
                                                      @RequestParam(name = "page_size", required = false) Integer pageSize,
                                                      @RequestParam(name = "ps", required = false) Integer legacyPageSize,
                                                      @RequestParam(name = "size", required = false) Integer tokenPageSize) {
        return pageResponse(topupOrderQueryService.listForUser(
                requireAuthContext().getUserId(), keyword, page,
                resolvePageSize(pageSize, legacyPageSize, tokenPageSize)));
    }

    @AdminAuth
    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listAll(@RequestParam(name = "keyword", required = false) String keyword,
                                                     @RequestParam(name = "p", required = false) Integer page,
                                                     @RequestParam(name = "page_size", required = false) Integer pageSize,
                                                     @RequestParam(name = "ps", required = false) Integer legacyPageSize,
                                                     @RequestParam(name = "size", required = false) Integer tokenPageSize) {
        return pageResponse(topupOrderQueryService.listForAdmin(
                keyword, page, resolvePageSize(pageSize, legacyPageSize, tokenPageSize)));
    }

    @AdminAuth
    @PostMapping("/complete")
    public ApiResponse<TopupCompletionView> completeMockOrder(
            @Valid @RequestBody TopupCompletionRequest request,
            HttpServletRequest httpServletRequest) {
        TopupCompletionResult result = topupOrderService.completeMockOrder(
                request.getTradeNo(), requireAuthContext().getUserId(), clientIpResolver.resolve(httpServletRequest));
        return ApiResponse.success(new TopupCompletionView(
                result.isAlreadyCompleted(), result.getCreditedQuota()), RequestContextHolder.getRequestId());
    }

    private ApiResponse<Map<String, Object>> pageResponse(MetadataPageResult<TopupOrderSummary> result) {
        // 返回 Go PageInfo 的字段形状，避免前端重复适配分页结构。
        List<TopupOrderView> items = new ArrayList<>(result.getItems().size());
        for (TopupOrderSummary summary : result.getItems()) {
            items.add(new TopupOrderView(
                    summary.getId(), summary.getUserId(), summary.getAmount(), summary.getMoney(),
                    summary.getTradeNo(), summary.getPaymentMethod(), summary.getPaymentProvider(),
                    summary.getCreateTime(), summary.getCompleteTime(), summary.getStatus()
            ));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", result.getTotal());
        data.put("page", result.getPage());
        data.put("page_size", result.getPageSize());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }

    private Integer resolvePageSize(Integer pageSize, Integer legacyPageSize, Integer tokenPageSize) {
        if (pageSize != null && pageSize != 0) {
            return pageSize;
        }
        if (legacyPageSize != null && legacyPageSize != 0) {
            return legacyPageSize;
        }
        return tokenPageSize;
    }
}
