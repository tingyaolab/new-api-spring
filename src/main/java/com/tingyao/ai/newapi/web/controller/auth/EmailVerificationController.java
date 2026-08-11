package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.domain.auth.email.model.EmailVerificationResult;
import com.tingyao.ai.newapi.web.annotation.TurnstileCheck;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供注册和邮箱绑定共用的公开验证码发送接口。 */
@RestController
@RequestMapping("/api")
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    /** 失败通过 success=false 返回，避免破坏 Go 前端的业务失败处理。 */
    @GetMapping("/verification")
    @TurnstileCheck
    public ApiResponse<Void> sendVerificationCode(@RequestParam(value = "email", required = false) String email) {
        EmailVerificationResult result = emailVerificationService.sendVerificationCode(email);
        if (!result.isSuccess()) {
            return ApiResponse.failure(result.getMessage(), RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }
}
