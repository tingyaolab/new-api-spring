package com.tingyao.ai.newapi.web.controller.user.self;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.user.self.UserSelfDeletionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前用户账号注销入口。 */
@UserAuth
@RestController
@RequestMapping("/api/user")
public class UserSelfDeletionController {

    private final UserSelfDeletionService userSelfDeletionService;

    public UserSelfDeletionController(UserSelfDeletionService userSelfDeletionService) {
        this.userSelfDeletionService = userSelfDeletionService;
    }

    @DeleteMapping("/self")
    public ApiResponse<Void> delete() {
        // 请求体中的任何用户标识均不参与删除目标选择。
        userSelfDeletionService.delete(requireUserId());
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return authContext.getUserId();
    }
}
