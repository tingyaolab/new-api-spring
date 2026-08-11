package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthEmailBindingService;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthCallbackService;
import com.tingyao.ai.newapi.domain.auth.oauth.OAuthStateGenerator;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthCallbackResult;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthOperationResult;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.auth.OAuthEmailBindRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供 OAuth state 和邮箱绑定基础接口。 */
@RestController
@RequestMapping("/api/oauth")
public class OAuthController {

    private final OAuthStateGenerator stateGenerator;
    private final UserSessionService userSessionService;
    private final OAuthEmailBindingService emailBindingService;
    private final OAuthCallbackService callbackService;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public OAuthController(OAuthStateGenerator stateGenerator,
                           UserSessionService userSessionService,
                           OAuthEmailBindingService emailBindingService,
                           OAuthCallbackService callbackService,
                           I18nService i18nService,
                           ObjectMapper objectMapper) {
        this.stateGenerator = stateGenerator;
        this.userSessionService = userSessionService;
        this.emailBindingService = emailBindingService;
        this.callbackService = callbackService;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/{provider}")
    public ResponseEntity<ApiResponse<Object>> callback(
            @PathVariable("provider") String provider,
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "error", required = false) String providerError,
            @RequestParam(value = "error_description", required = false) String errorDescription,
            HttpServletRequest request) {
        OAuthCallbackResult result = callbackService.handle(
                provider, code, state, providerError, errorDescription, request);
        ApiResponse<Object> response;
        if (result.isSuccess()) {
            String message = result.isBind()
                    ? i18nService.translate(I18nMessageKeys.OAUTH_BIND_SUCCESS)
                    : "";
            response = ApiResponse.success(message, result.getData(), RequestContextHolder.getRequestId());
        } else {
            String message = result.getDirectMessage() != null
                    ? result.getDirectMessage()
                    : i18nService.translate(result.getMessageKey(), result.getParameters());
            response = ApiResponse.failure(message, null, RequestContextHolder.getRequestId());
        }
        return ResponseEntity.status(result.getHttpStatus()).body(response);
    }

    @GetMapping("/state")
    public ApiResponse<String> generateState(
            @RequestParam(value = "aff", required = false, defaultValue = "") String affiliateCode,
            HttpServletRequest request) {
        String state = stateGenerator.generate();
        userSessionService.writeOAuthState(request, state, affiliateCode);
        return ApiResponse.success(state, RequestContextHolder.getRequestId());
    }

    @UserAuth
    @PostMapping("/email/bind")
    public ApiResponse<Void> bindEmail(@RequestBody(required = false) String requestBody) {
        OAuthEmailBindRequest request = parseBindRequest(requestBody);
        if (request == null) {
            return failure(I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        OAuthOperationResult result = emailBindingService.bind(requireUserId(), request.getEmail(), request.getCode());
        if (!result.isSuccess()) {
            return failure(result.getMessageKey());
        }
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private OAuthEmailBindRequest parseBindRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            return null;
        }
        try {
            OAuthEmailBindRequest request = objectMapper.readValue(requestBody, OAuthEmailBindRequest.class);
            if (request.getEmail() == null || request.getEmail().isBlank()
                    || request.getCode() == null || request.getCode().isBlank()) {
                return null;
            }
            return request;
        } catch (Exception exception) {
            return null;
        }
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        return authContext == null ? null : authContext.getUserId();
    }

    private ApiResponse<Void> failure(String messageKey) {
        return ApiResponse.failure(i18nService.translate(messageKey), RequestContextHolder.getRequestId());
    }
}
