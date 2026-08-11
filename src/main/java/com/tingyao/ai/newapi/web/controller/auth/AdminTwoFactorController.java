package com.tingyao.ai.newapi.web.controller.auth;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.twofactor.AdminTwoFactorService;
import com.tingyao.ai.newapi.domain.security.twofactor.model.TwoFactorOperationResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.user.TwoFactorStatsView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminAuth
@RestController
@RequestMapping("/api/user")
public class AdminTwoFactorController {

    private final AdminTwoFactorService adminTwoFactorService;
    private final I18nService i18nService;

    public AdminTwoFactorController(AdminTwoFactorService adminTwoFactorService,
                                    I18nService i18nService) {
        this.adminTwoFactorService = adminTwoFactorService;
        this.i18nService = i18nService;
    }

    @GetMapping("/2fa/stats")
    public ApiResponse<TwoFactorStatsView> stats() {
        return toResponse(adminTwoFactorService.getStats());
    }

    @DeleteMapping("/{id}/2fa")
    public ApiResponse<Void> forceDisable(@PathVariable("id") String userId) {
        Integer parsedUserId;
        try {
            parsedUserId = Integer.valueOf(userId);
        } catch (NumberFormatException exception) {
            return failure(I18nMessageKeys.TWOFA_ADMIN_USER_ID_INVALID);
        }
        return toResponse(adminTwoFactorService.forceDisable(parsedUserId, requireActor()));
    }

    private AuthContext requireActor() {
        return AuthContextHolder.get();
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
