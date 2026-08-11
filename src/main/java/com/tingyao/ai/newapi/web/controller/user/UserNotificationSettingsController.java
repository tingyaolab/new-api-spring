package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.notification.UserNotificationSettingsService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettingsUpdateCommand;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.notification.UserNotificationSettingsRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 用户通知偏好保存入口。 */
@UserAuth
@RestController
@RequestMapping("/api/user")
public class UserNotificationSettingsController {

    private final UserNotificationSettingsService userNotificationSettingsService;

    public UserNotificationSettingsController(UserNotificationSettingsService userNotificationSettingsService) {
        this.userNotificationSettingsService = userNotificationSettingsService;
    }

    @PutMapping("/setting")
    public ApiResponse<Void> update(@RequestBody(required = false) UserNotificationSettingsRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Notification settings request is required");
        }
        // 该接口只更新当前登录用户，不接受请求体中的用户标识。
        userNotificationSettingsService.update(requireUserId(), toCommand(request));
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private Integer requireUserId() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext.getUserId();
    }

    private UserNotificationSettingsUpdateCommand toCommand(UserNotificationSettingsRequest request) {
        UserNotificationSettingsUpdateCommand command = new UserNotificationSettingsUpdateCommand();
        command.setNotifyType(request.getNotifyType());
        command.setQuotaWarningThreshold(request.getQuotaWarningThreshold());
        command.setNotificationEmail(request.getNotificationEmail());
        command.setWebhookUrl(request.getWebhookUrl());
        command.setWebhookSecret(request.getWebhookSecret());
        command.setBarkUrl(request.getBarkUrl());
        command.setGotifyUrl(request.getGotifyUrl());
        command.setGotifyToken(request.getGotifyToken());
        command.setGotifyPriority(request.getGotifyPriority());
        command.setUpstreamModelUpdateNotifyEnabled(request.getUpstreamModelUpdateNotifyEnabled());
        command.setAcceptUnsetModelRatioModel(request.isAcceptUnsetModelRatioModel());
        command.setRecordIpLog(request.isRecordIpLog());
        return command;
    }
}
