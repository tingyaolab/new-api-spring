package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.twofactor.TwoFactorLoginService;
import com.tingyao.ai.newapi.domain.security.twofactor.TwoFactorManagementService;
import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorBackupCodesView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorCodeRequest;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorSetupView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供 2FA 登录和用户自助管理接口。 */
@RestController
@RequestMapping("/api/user")
public class TwoFactorController {

    private final TwoFactorLoginService loginService;
    private final TwoFactorManagementService managementService;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public TwoFactorController(TwoFactorLoginService loginService,
                               TwoFactorManagementService managementService,
                               I18nService i18nService,
                               ObjectMapper objectMapper) {
        this.loginService = loginService;
        this.managementService = managementService;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/login/2fa")
    public ApiResponse<CurrentUserView> login(@RequestBody(required = false) String requestBody,
                                              HttpServletRequest request) {
        TwoFactorCodeRequest codeRequest = parseCodeRequest(requestBody);
        if (codeRequest == null) {
            return failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        return toResponse(loginService.login(codeRequest.getCode(), request));
    }

    @UserAuth
    @PostMapping("/2fa/setup")
    public ApiResponse<TwoFactorSetupView> setup(HttpServletRequest request) {
        return toResponse(managementService.setup(requireUserId(), request));
    }

    @UserAuth
    @PostMapping("/2fa/enable")
    public ApiResponse<Void> enable(@RequestBody(required = false) String requestBody,
                                    HttpServletRequest request) {
        TwoFactorCodeRequest codeRequest = parseCodeRequest(requestBody);
        if (codeRequest == null) {
            return failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        return toResponse(managementService.enable(requireUserId(), codeRequest.getCode(), request));
    }

    @UserAuth
    @PostMapping("/2fa/disable")
    public ApiResponse<Void> disable(@RequestBody(required = false) String requestBody,
                                     HttpServletRequest request) {
        TwoFactorCodeRequest codeRequest = parseCodeRequest(requestBody);
        if (codeRequest == null) {
            return failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        return toResponse(managementService.disable(requireUserId(), codeRequest.getCode(), request));
    }

    @UserAuth
    @PostMapping("/2fa/backup_codes")
    public ApiResponse<TwoFactorBackupCodesView> regenerateBackupCodes(
            @RequestBody(required = false) String requestBody,
            HttpServletRequest request) {
        TwoFactorCodeRequest codeRequest = parseCodeRequest(requestBody);
        if (codeRequest == null) {
            return failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        return toResponse(managementService.regenerateBackupCodes(requireUserId(), codeRequest.getCode(), request));
    }

    private TwoFactorCodeRequest parseCodeRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            return null;
        }
        try {
            TwoFactorCodeRequest request = objectMapper.readValue(requestBody, TwoFactorCodeRequest.class);
            return request.getCode() == null || request.getCode().isBlank() ? null : request;
        } catch (Exception exception) {
            return null;
        }
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        return authContext == null ? null : authContext.getUserId();
    }

    private <T> ApiResponse<T> toResponse(TwoFactorOperationResult<T> result) {
        String message = i18nService.translate(result.getMessageKey(), result.getTemplateData());
        if (!result.isSuccess()) {
            return ApiResponse.failure(message, (T) null, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(message, result.getData(), RequestContextHolder.getRequestId());
    }

    private <T> ApiResponse<T> failure(String messageKey) {
        return ApiResponse.failure(i18nService.translate(messageKey), (T) null, RequestContextHolder.getRequestId());
    }
}
