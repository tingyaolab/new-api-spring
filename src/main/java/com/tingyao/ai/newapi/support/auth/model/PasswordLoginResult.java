package com.tingyao.ai.newapi.support.auth.model;

import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;

/** 区分密码登录完成与等待 2FA 的两种成功状态。 */
public class PasswordLoginResult {

    private final boolean requireTwoFactor;
    private final CurrentUserView currentUser;

    private PasswordLoginResult(boolean requireTwoFactor, CurrentUserView currentUser) {
        this.requireTwoFactor = requireTwoFactor;
        this.currentUser = currentUser;
    }

    public static PasswordLoginResult completed(CurrentUserView currentUser) {
        return new PasswordLoginResult(false, currentUser);
    }

    public static PasswordLoginResult requireTwoFactor() {
        return new PasswordLoginResult(true, null);
    }

    public boolean isRequireTwoFactor() {
        return requireTwoFactor;
    }

    public CurrentUserView getCurrentUser() {
        return currentUser;
    }
}
