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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@UserAuth
@RequestMapping("/api/user/models")
public class UserModelController {

    private final UserModelQueryService userModelQueryService;

    public UserModelController(UserModelQueryService userModelQueryService) {
        this.userModelQueryService = userModelQueryService;
    }

    @GetMapping({"", "/"})
    public ApiResponse<List<String>> listUserModels(@RequestParam(name = "group", required = false) String group) {
        return ApiResponse.success(
                userModelQueryService.listUserModels(requireAuthContext(), group),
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
