package com.tingyao.ai.newapi.web.controller.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.auth.oauth.model.OAuthCallbackResult;
import com.tingyao.ai.newapi.domain.auth.wechat.WeChatAuthenticationService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.auth.WeChatBindRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提供微信登录与账号绑定兼容接口。 */
@RestController
@RequestMapping("/api/oauth/wechat")
public class WeChatOAuthController {

    private final WeChatAuthenticationService authenticationService;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public WeChatOAuthController(WeChatAuthenticationService authenticationService,
                                 I18nService i18nService,
                                 ObjectMapper objectMapper) {
        this.authenticationService = authenticationService;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Object>> login(
            @RequestParam(value = "code", required = false) String code,
            HttpServletRequest request) {
        return toResponse(authenticationService.login(code, request));
    }

    /** POST 为 Go 标准契约。 */
    @UserAuth
    @PostMapping("/bind")
    public ResponseEntity<ApiResponse<Object>> bind(@RequestBody(required = false) String requestBody) {
        WeChatBindRequest request = parseRequest(requestBody);
        if (request == null) {
            return invalidRequest();
        }
        return toResponse(authenticationService.bind(requireUserId(), request.getCode()));
    }

    /** GET 仅兼容默认前端当前调用，仍要求用户登录。 */
    @UserAuth
    @GetMapping("/bind")
    public ResponseEntity<ApiResponse<Object>> bindCompatibility(
            @RequestParam(value = "code", required = false) String code) {
        if (code == null || code.isBlank()) {
            return invalidRequest();
        }
        return toResponse(authenticationService.bind(requireUserId(), code));
    }

    private WeChatBindRequest parseRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            return null;
        }
        try {
            WeChatBindRequest request = objectMapper.readValue(requestBody, WeChatBindRequest.class);
            return request.getCode() == null || request.getCode().isBlank() ? null : request;
        } catch (Exception exception) {
            return null;
        }
    }

    private ResponseEntity<ApiResponse<Object>> toResponse(OAuthCallbackResult result) {
        ApiResponse<Object> response;
        if (result.isSuccess()) {
            String message = result.isBind()
                    ? i18nService.translate(I18nMessageKeys.OAUTH_BIND_SUCCESS)
                    : "";
            response = ApiResponse.success(message, result.getData(), RequestContextHolder.getRequestId());
        } else {
            String message = i18nService.translate(result.getMessageKey(), result.getParameters());
            response = ApiResponse.failure(message, null, RequestContextHolder.getRequestId());
        }
        return ResponseEntity.status(result.getHttpStatus()).body(response);
    }

    private ResponseEntity<ApiResponse<Object>> invalidRequest() {
        String message = i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS);
        ApiResponse<Object> response = ApiResponse.failure(message, null, RequestContextHolder.getRequestId());
        return ResponseEntity.ok(response);
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        return authContext == null ? null : authContext.getUserId();
    }
}
