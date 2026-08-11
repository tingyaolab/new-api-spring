package com.tingyao.ai.newapi.web.controller.security;

import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationResult;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.security.SecureVerificationRequest;
import com.tingyao.ai.newapi.web.dto.security.SecureVerificationView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供高风险操作前的通用安全验证入口。 */
@RestController
@RequestMapping("/api")
public class SecureVerificationController {

    private final SecureVerificationService secureVerificationService;

    public SecureVerificationController(SecureVerificationService secureVerificationService) {
        this.secureVerificationService = secureVerificationService;
    }

    @UserAuth
    @PostMapping("/verify")
    public ApiResponse<SecureVerificationView> verify(@RequestBody(required = false) SecureVerificationRequest request,
                                                       HttpServletRequest httpServletRequest) {
        SecureVerificationResult result = secureVerificationService.verify(
                AuthContextHolder.get().getUserId(),
                request,
                httpServletRequest
        );
        if (!result.isSuccess()) {
            return ApiResponse.failure(result.getMessage(), null, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(result.getMessage(), result.getView(), RequestContextHolder.getRequestId());
    }
}
