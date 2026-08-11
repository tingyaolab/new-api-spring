package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.UserModelQueryService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class UserGroupController {

    private final UserModelQueryService userModelQueryService;

    public UserGroupController(UserModelQueryService userModelQueryService) {
        this.userModelQueryService = userModelQueryService;
    }

    @GetMapping("/api/user/groups")
    public ApiResponse<Map<String, Map<String, Object>>> listPublicUserGroups() {
        return ApiResponse.success(
                userModelQueryService.listPublicUserGroups(),
                RequestContextHolder.getRequestId()
        );
    }

    @UserAuth
    @GetMapping("/api/user/self/groups")
    public ApiResponse<Map<String, Map<String, Object>>> listUserGroups() {
        return ApiResponse.success(
                userModelQueryService.listUserGroups(requireAuthContext()),
                RequestContextHolder.getRequestId()
        );
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }
}
