package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationService;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.model.PasswordLoginResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.TurnstileCheck;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import com.tingyao.ai.newapi.web.dto.auth.LoginRequest;
import com.tingyao.ai.newapi.web.dto.auth.RegisterRequest;
import com.tingyao.ai.newapi.web.dto.auth.UserSelfView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class AuthController {

    private final AuthService authService;
    private final UserRegistrationService userRegistrationService;
    private final I18nService i18nService;

    public AuthController(AuthService authService,
                          UserRegistrationService userRegistrationService,
                          I18nService i18nService) {
        this.authService = authService;
        this.userRegistrationService = userRegistrationService;
        this.i18nService = i18nService;
    }

    @PostMapping("/login")
    @TurnstileCheck
    public ApiResponse<?> login(@Valid @RequestBody LoginRequest request,
                                HttpServletRequest httpServletRequest) {
        PasswordLoginResult loginResult = authService.login(request, httpServletRequest);
        if (loginResult.isRequireTwoFactor()) {
            String message = i18nService.translate(I18nMessageKeys.USER_REQUIRE_2FA);
            return ApiResponse.success(message, Map.of("require_2fa", true), RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(loginResult.getCurrentUser(), RequestContextHolder.getRequestId());
    }

    @PostMapping("/register")
    @TurnstileCheck
    public ApiResponse<Void> register(@RequestBody RegisterRequest request) {
        userRegistrationService.register(request);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @GetMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest httpServletRequest) {
        authService.logout(httpServletRequest);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @UserAuth
    @GetMapping("/self")
    public ApiResponse<UserSelfView> currentUser() {
        return ApiResponse.success(authService.getCurrentUser(), RequestContextHolder.getRequestId());
    }

    @UserAuth
    @GetMapping("/token")
    public ApiResponse<String> issueAccessToken() {
        return ApiResponse.success(authService.generateAccessToken(), RequestContextHolder.getRequestId());
    }
}
