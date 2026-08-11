package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateWalletService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.payment.AffiliateTransferRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供 Go 默认钱包前端的返利码与返利额度接口。 */
@RestController
@RequestMapping("/api/user")
public class AffiliateWalletController {

    private final AffiliateWalletService affiliateWalletService;

    public AffiliateWalletController(AffiliateWalletService affiliateWalletService) {
        this.affiliateWalletService = affiliateWalletService;
    }

    /** 返回当前用户的邀请码，空值由应用服务按需生成。 */
    @UserAuth
    @GetMapping("/aff")
    public ApiResponse<String> getAffiliateCode() {
        return ApiResponse.success(affiliateWalletService.getAffiliateCode(requireUserId()),
                RequestContextHolder.getRequestId());
    }

    /** 合规确认后将返利额度原子地转入用户钱包。 */
    @UserAuth
    @PostMapping("/aff_transfer")
    public ApiResponse<Void> transferAffiliateQuota(@RequestBody AffiliateTransferRequest request) {
        affiliateWalletService.transferAffiliateQuota(requireUserId(), request.getQuota());
        return ApiResponse.success("转移成功", null, RequestContextHolder.getRequestId());
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext.getUserId();
    }
}
