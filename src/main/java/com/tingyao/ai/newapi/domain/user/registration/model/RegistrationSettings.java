package com.tingyao.ai.newapi.domain.user.registration.model;

/** 注册流程读取的运行时设置快照。 */
public class RegistrationSettings {

    /** 是否允许注册。 */
    private final boolean registerEnabled;

    /** 是否允许密码注册。 */
    private final boolean passwordRegisterEnabled;

    /** 是否要求邮箱验证码。 */
    private final boolean emailVerificationEnabled;

    /** 注册赠送额度。 */
    private final int quotaForNewUser;

    /** 邀请人赠送额度。 */
    private final int quotaForInviter;

    /** 被邀请人赠送额度。 */
    private final int quotaForInvitee;

    /** 初始令牌是否使用 auto 分组。 */
    private final boolean defaultUseAutoGroup;

    public RegistrationSettings(boolean registerEnabled,
                                boolean passwordRegisterEnabled,
                                boolean emailVerificationEnabled,
                                int quotaForNewUser,
                                int quotaForInviter,
                                int quotaForInvitee,
                                boolean defaultUseAutoGroup) {
        this.registerEnabled = registerEnabled;
        this.passwordRegisterEnabled = passwordRegisterEnabled;
        this.emailVerificationEnabled = emailVerificationEnabled;
        this.quotaForNewUser = quotaForNewUser;
        this.quotaForInviter = quotaForInviter;
        this.quotaForInvitee = quotaForInvitee;
        this.defaultUseAutoGroup = defaultUseAutoGroup;
    }

    public boolean isRegisterEnabled() {
        return registerEnabled;
    }

    public boolean isPasswordRegisterEnabled() {
        return passwordRegisterEnabled;
    }

    public boolean isEmailVerificationEnabled() {
        return emailVerificationEnabled;
    }

    public int getQuotaForNewUser() {
        return quotaForNewUser;
    }

    public int getQuotaForInviter() {
        return quotaForInviter;
    }

    public int getQuotaForInvitee() {
        return quotaForInvitee;
    }

    public boolean isDefaultUseAutoGroup() {
        return defaultUseAutoGroup;
    }
}
