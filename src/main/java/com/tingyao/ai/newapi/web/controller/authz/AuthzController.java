package com.tingyao.ai.newapi.web.controller.authz;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.authz.PermissionCatalogView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminAuth
@RestController
@RequestMapping("/api/authz")
public class AuthzController {

    private final AuthzService authzService;

    public AuthzController(AuthzService authzService) {
        this.authzService = authzService;
    }

    @GetMapping("/catalog")
    public ApiResponse<PermissionCatalogView> getCatalog() {
        // 前端权限编辑器依赖该目录
        return ApiResponse.success(authzService.getCatalog(), RequestContextHolder.getRequestId());
    }
}
