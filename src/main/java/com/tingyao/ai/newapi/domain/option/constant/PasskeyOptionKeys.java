package com.tingyao.ai.newapi.domain.option.constant;

/** Go passkey 模块的权威 Option key 和默认值。 */
public final class PasskeyOptionKeys {

    /** Passkey 登录开关。 */
    public static final String ENABLED = "passkey.enabled";

    /** RP 显示名称。 */
    public static final String RP_DISPLAY_NAME = "passkey.rp_display_name";

    /** RP ID。 */
    public static final String RP_ID = "passkey.rp_id";

    /** 逗号分隔的允许 Origin。 */
    public static final String ORIGINS = "passkey.origins";

    /** 是否允许 HTTP Origin。 */
    public static final String ALLOW_INSECURE_ORIGIN = "passkey.allow_insecure_origin";

    /** 用户验证偏好。 */
    public static final String USER_VERIFICATION = "passkey.user_verification";

    /** 认证器附件偏好。 */
    public static final String ATTACHMENT_PREFERENCE = "passkey.attachment_preference";

    /** Go 默认的用户验证偏好。 */
    public static final String DEFAULT_USER_VERIFICATION = "preferred";

    private PasskeyOptionKeys() {
    }
}
