package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.checkin.CheckinService;
import com.tingyao.ai.newapi.web.annotation.TurnstileCheck;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinResultView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatusView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 用户每日签到接口 */
@RestController
@UserAuth
@RequestMapping("/api/user/checkin")
public class CheckinController {

    private final CheckinService checkinService;

    public CheckinController(CheckinService checkinService) {
        this.checkinService = checkinService;
    }

    /** 查询指定月份的签到状态 */
    @GetMapping
    public ApiResponse<CheckinStatusView> getStatus(@RequestParam(name = "month", required = false) String month) {
        AuthContext authContext = requireAuthContext();
        CheckinStatusView statusView = checkinService.getStatus(authContext.getUserId(), month);
        return ApiResponse.success(statusView, RequestContextHolder.getRequestId());
    }

    /** 执行一次每日签到 */
    @PostMapping
    @TurnstileCheck
    public ApiResponse<CheckinResultView> performCheckin() {
        AuthContext authContext = requireAuthContext();
        CheckinResultView resultView = checkinService.performCheckin(
                authContext.getUserId(),
                authContext.getUsername()
        );
        return ApiResponse.success("签到成功", resultView, RequestContextHolder.getRequestId());
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }
}
