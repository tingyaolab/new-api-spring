package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.auth.passwordreset.PasswordResetService;
import com.tingyao.ai.newapi.domain.auth.passwordreset.model.PasswordResetResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.TurnstileCheck;
import com.tingyao.ai.newapi.web.dto.auth.PasswordResetRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供公开密码重置邮件与确认接口。 */
@RestController
@RequestMapping("/api")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public PasswordResetController(PasswordResetService passwordResetService,
                                   I18nService i18nService,
                                   ObjectMapper objectMapper) {
        this.passwordResetService = passwordResetService;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/reset_password")
    @TurnstileCheck
    public ApiResponse<Void> sendResetEmail(@RequestParam(value = "email", required = false) String email) {
        PasswordResetResult result = passwordResetService.sendResetEmail(email);
        if (!result.isSuccess()) {
            return ApiResponse.failure(i18nService.translate(result.getMessageKey()), requestId());
        }
        return ApiResponse.success(requestId());
    }

    /** 读取原始 JSON，使格式错误也能按 Go 的 HTTP 200 业务失败返回。 */
    @PostMapping("/user/reset")
    public ApiResponse<?> resetPassword(@RequestBody(required = false) String requestBody) {
        PasswordResetRequest request = parseRequest(requestBody);
        if (request == null) {
            return ApiResponse.failure(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS), requestId());
        }

        PasswordResetResult result = passwordResetService.resetPassword(request.getEmail(), request.getToken());
        if (!result.isSuccess()) {
            return ApiResponse.failure(i18nService.translate(result.getMessageKey()), requestId());
        }
        return ApiResponse.success(result.getPassword(), requestId());
    }

    private PasswordResetRequest parseRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(requestBody, PasswordResetRequest.class);
        } catch (Exception exception) {
            return null;
        }
    }

    private String requestId() {
        return RequestContextHolder.getRequestId();
    }
}
