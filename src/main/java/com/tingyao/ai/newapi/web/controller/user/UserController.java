package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.passkey.PasskeyService;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyOperationResult;
import com.tingyao.ai.newapi.domain.user.UserCommandService;
import com.tingyao.ai.newapi.domain.user.UserPageResult;
import com.tingyao.ai.newapi.domain.user.UserQueryService;
import com.tingyao.ai.newapi.domain.user.UserSearchCriteria;
import com.tingyao.ai.newapi.domain.user.admin.AdminUserDeletionService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.user.UserCreateRequest;
import com.tingyao.ai.newapi.web.dto.user.UserDetailView;
import com.tingyao.ai.newapi.web.dto.user.UserListItemView;
import com.tingyao.ai.newapi.web.dto.user.UserManageRequest;
import com.tingyao.ai.newapi.web.dto.user.UserManageResultView;
import com.tingyao.ai.newapi.web.dto.user.UserUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@AdminAuth
@RequestMapping("/api/user")
public class UserController {

    private final UserQueryService userQueryService;
    private final UserCommandService userCommandService;
    private final PasskeyService passkeyService;
    private final AdminUserDeletionService adminUserDeletionService;

    public UserController(UserQueryService userQueryService,
                          UserCommandService userCommandService,
                          PasskeyService passkeyService,
                          AdminUserDeletionService adminUserDeletionService) {
        this.userQueryService = userQueryService;
        this.userCommandService = userCommandService;
        this.passkeyService = passkeyService;
        this.adminUserDeletionService = adminUserDeletionService;
    }

    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listUsers(@RequestParam(name = "p", defaultValue = "1") int page,
                                                      @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        UserPageResult<UserListItemView> pageResult = userQueryService.listUsers(buildCriteria(null, null, null, null, page, pageSize));
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @GetMapping("/search")
    public ApiResponse<Map<String, Object>> searchUsers(@RequestParam(name = "keyword", required = false) String keyword,
                                                        @RequestParam(name = "group", required = false) String userGroup,
                                                        @RequestParam(name = "role", required = false) Integer role,
                                                        @RequestParam(name = "status", required = false) Integer status,
                                                        @RequestParam(name = "p", defaultValue = "1") int page,
                                                        @RequestParam(name = "page_size", defaultValue = "10") int pageSize) {
        UserPageResult<UserListItemView> pageResult = userQueryService.listUsers(
                buildCriteria(keyword, userGroup, role, status, page, pageSize)
        );
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @GetMapping("/{id}")
    public ApiResponse<UserDetailView> getUser(@PathVariable Integer id) {
        UserDetailView detailView = userQueryService.getUserDetail(id, requireActor());
        return ApiResponse.success(detailView, RequestContextHolder.getRequestId());
    }

    @PostMapping({"", "/"})
    public ApiResponse<Void> createUser(@Valid @RequestBody UserCreateRequest request) {
        userCommandService.createUser(request, requireActor());
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PutMapping({"", "/"})
    public ApiResponse<Void> updateUser(@Valid @RequestBody UserUpdateRequest request) {
        userCommandService.updateUser(request, requireActor());
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PostMapping("/manage")
    public ApiResponse<UserManageResultView> manageUser(@Valid @RequestBody UserManageRequest request) {
        UserManageResultView resultView = userCommandService.manageUser(request, requireActor());
        return ApiResponse.success(resultView, RequestContextHolder.getRequestId());
    }

    @DeleteMapping({"/{id}", "/{id}/"})
    public ApiResponse<Void> deleteUser(@PathVariable Integer id) {
        adminUserDeletionService.delete(id, requireActor());
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}/reset_passkey")
    public ApiResponse<Void> resetPasskey(@PathVariable Integer id) {
        PasskeyOperationResult<Void> result = passkeyService.resetPasskey(id, requireActor());
        if (!result.isSuccess()) {
            return ApiResponse.failure(result.getMessage(), RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(result.getMessage(), null, RequestContextHolder.getRequestId());
    }

    private UserSearchCriteria buildCriteria(String keyword,
                                             String userGroup,
                                             Integer role,
                                             Integer status,
                                             int page,
                                             int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "page and page_size must be greater than zero");
        }
        return new UserSearchCriteria(keyword, userGroup, role, status, page, pageSize);
    }

    private Map<String, Object> toPageData(UserPageResult<UserListItemView> pageResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }

    private AuthContext requireActor() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }
}
