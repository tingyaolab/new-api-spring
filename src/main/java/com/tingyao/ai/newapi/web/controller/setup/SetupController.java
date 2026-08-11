package com.tingyao.ai.newapi.web.controller.setup;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.setup.SetupInitializationService;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationCommand;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationResult;
import com.tingyao.ai.newapi.web.dto.setup.SetupSubmitRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 处理首次安装向导的匿名提交。 */
@RestController
public class SetupController {

    private final SetupInitializationService setupInitializationService;

    public SetupController(SetupInitializationService setupInitializationService) {
        this.setupInitializationService = setupInitializationService;
    }

    @PostMapping("/api/setup")
    public ApiResponse<Void> setup(@RequestBody(required = false) SetupSubmitRequest request) {
        SetupInitializationResult result = setupInitializationService.initialize(toCommand(request));
        if (!result.isSuccessful()) {
            return ApiResponse.failure(result.getMessage(), RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(result.getMessage(), null, RequestContextHolder.getRequestId());
    }

    private SetupInitializationCommand toCommand(SetupSubmitRequest request) {
        if (request == null) {
            return null;
        }

        SetupInitializationCommand command = new SetupInitializationCommand();
        command.setUsername(request.getUsername());
        command.setPassword(request.getPassword());
        command.setConfirmPassword(request.getConfirmPassword());
        command.setSelfUseModeEnabled(request.isSelfUseModeEnabled());
        command.setDemoSiteEnabled(request.isDemoSiteEnabled());
        return command;
    }
}
