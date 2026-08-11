package com.tingyao.ai.newapi.web.controller.user.self;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.user.self.UserSelfUpdateService;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateCommand;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateMode;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.user.self.UserSelfUpdateRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前用户资料与界面偏好更新入口。 */
@UserAuth
@RestController
@RequestMapping("/api/user")
public class UserSelfUpdateController {

    private final UserSelfUpdateService userSelfUpdateService;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public UserSelfUpdateController(UserSelfUpdateService userSelfUpdateService,
                                    I18nService i18nService,
                                    ObjectMapper objectMapper) {
        this.userSelfUpdateService = userSelfUpdateService;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @PutMapping("/self")
    public ApiResponse<Void> update(@RequestBody(required = false) String requestBody) {
        UserSelfUpdateRequest request = parseRequest(requestBody);
        UserSelfUpdateMode updateMode = userSelfUpdateService.update(requireUserId(), toCommand(request));
        if (updateMode.isSettingUpdate()) {
            String message = i18nService.translate(I18nMessageKeys.COMMON_UPDATE_SUCCESS);
            return ApiResponse.success(message, null, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private UserSelfUpdateRequest parseRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            throw invalidParamsException();
        }
        try {
            UserSelfUpdateRequest request = objectMapper.readValue(requestBody, UserSelfUpdateRequest.class);
            if (request == null || hasInvalidProfileRequest(request)) {
                throw invalidParamsException();
            }
            return request;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalidParamsException();
        }
    }

    private boolean hasInvalidProfileRequest(UserSelfUpdateRequest request) {
        // 设置分支在 Go 中先于资料反序列化，不能被无关资料字段阻断。
        return request.hasInvalidProfileFieldType()
                && !request.isSidebarModulesPresent()
                && !request.isLanguagePresent();
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return authContext.getUserId();
    }

    private UserSelfUpdateCommand toCommand(UserSelfUpdateRequest request) {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setUsername(request.getUsername());
        command.setDisplayName(request.getDisplayName());
        command.setPassword(request.getPassword());
        command.setOriginalPassword(request.getOriginalPassword());
        command.setSidebarModules(request.getSidebarModules());
        command.setLanguage(request.getLanguage());
        command.setSidebarModulesPresent(request.isSidebarModulesPresent());
        command.setLanguagePresent(request.isLanguagePresent());
        return command;
    }

    private I18nBusinessException invalidParamsException() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
    }
}
