package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.user.security.UserSecurityStatusService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.user.PasskeyStatusView;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatusView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@UserAuth
@RequestMapping("/api/user")
public class UserSecurityStatusController {

    private final UserSecurityStatusService userSecurityStatusService;

    public UserSecurityStatusController(UserSecurityStatusService userSecurityStatusService) {
        this.userSecurityStatusService = userSecurityStatusService;
    }

    /** 返回当前登录用户的两步验证状态。 */
    @GetMapping("/2fa/status")
    public ApiResponse<TwoFactorStatusView> getTwoFactorStatus() {
        return ApiResponse.success(
                userSecurityStatusService.getTwoFactorStatus(requireUserId()),
                RequestContextHolder.getRequestId()
        );
    }

    /** 返回当前登录用户的 Passkey 绑定状态。 */
    @GetMapping("/passkey")
    public ApiResponse<PasskeyStatusView> getPasskeyStatus() {
        return ApiResponse.success(
                userSecurityStatusService.getPasskeyStatus(requireUserId()),
                RequestContextHolder.getRequestId()
        );
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext.getUserId();
    }
}
