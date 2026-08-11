package com.tingyao.ai.newapi.support.status.passkey.model;

import lombok.Getter;

/** /api/status 暴露的 Passkey 配置快照。 */
@Getter
public class PasskeyStatusSettings {

    /** 登录开关。 */
    private final boolean enabled;

    /** RP 显示名称。 */
    private final String displayName;

    /** RP ID。 */
    private final String relyingPartyId;

    /** 原始 Origin 配置字符串。 */
    private final String origins;

    /** 非安全 Origin 开关。 */
    private final boolean allowInsecureOrigin;

    /** 用户验证偏好。 */
    private final String userVerification;

    /** 认证器附件偏好。 */
    private final String attachmentPreference;

    public PasskeyStatusSettings(boolean enabled,
                                 String displayName,
                                 String relyingPartyId,
                                 String origins,
                                 boolean allowInsecureOrigin,
                                 String userVerification,
                                 String attachmentPreference) {
        this.enabled = enabled;
        this.displayName = displayName;
        this.relyingPartyId = relyingPartyId;
        this.origins = origins;
        this.allowInsecureOrigin = allowInsecureOrigin;
        this.userVerification = userVerification;
        this.attachmentPreference = attachmentPreference;
    }
}
