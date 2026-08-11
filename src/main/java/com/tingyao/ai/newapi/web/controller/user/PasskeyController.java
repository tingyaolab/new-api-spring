package com.tingyao.ai.newapi.web.controller.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.passkey.PasskeyService;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyOperationResult;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供 Go 对应的 Passkey 注册、登录、验证和解绑 HTTP 接入。 */
@RestController
@RequestMapping("/api/user")
public class PasskeyController {

    private final PasskeyService passkeyService;

    public PasskeyController(PasskeyService passkeyService) {
        this.passkeyService = passkeyService;
    }

    @PostMapping("/passkey/login/begin")
    public ApiResponse<JsonNode> beginLogin(HttpServletRequest request) {
        return toResponse(passkeyService.beginLogin(request));
    }

    @PostMapping("/passkey/login/finish")
    public ApiResponse<CurrentUserView> finishLogin(@RequestBody JsonNode payload,
                                                    HttpServletRequest request) {
        return toResponse(passkeyService.finishLogin(request, payload));
    }

    @UserAuth
    @PostMapping("/passkey/register/begin")
    public ApiResponse<JsonNode> beginRegistration(HttpServletRequest request) {
        return toResponse(passkeyService.beginRegistration(request));
    }

    @UserAuth
    @PostMapping("/passkey/register/finish")
    public ApiResponse<Void> finishRegistration(@RequestBody JsonNode payload,
                                                HttpServletRequest request) {
        return toResponse(passkeyService.finishRegistration(request, payload));
    }

    @UserAuth
    @PostMapping("/passkey/verify/begin")
    public ApiResponse<JsonNode> beginVerification(HttpServletRequest request) {
        return toResponse(passkeyService.beginVerification(request));
    }

    @UserAuth
    @PostMapping("/passkey/verify/finish")
    public ApiResponse<Void> finishVerification(@RequestBody JsonNode payload,
                                                HttpServletRequest request) {
        return toResponse(passkeyService.finishVerification(request, payload));
    }

    @UserAuth
    @DeleteMapping("/passkey")
    public ApiResponse<Void> deletePasskey(HttpServletRequest request) {
        return toResponse(passkeyService.deletePasskey(request));
    }

    private <T> ApiResponse<T> toResponse(PasskeyOperationResult<T> result) {
        if (!result.isSuccess()) {
            return ApiResponse.failure(result.getMessage(), (T) null, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(result.getMessage(), result.getData(), RequestContextHolder.getRequestId());
    }
}
