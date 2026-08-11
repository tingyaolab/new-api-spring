package com.tingyao.ai.newapi.domain.option.constant;

/** Go general_setting 配置键与默认值。 */
public final class GeneralSettingOptionKeys {

    /** 前端文档链接。 */
    public static final String DOCS_LINK = "general_setting.docs_link";

    /** 是否启用保活 Ping。 */
    public static final String PING_INTERVAL_ENABLED = "general_setting.ping_interval_enabled";

    /** 保活 Ping 间隔秒数。 */
    public static final String PING_INTERVAL_SECONDS = "general_setting.ping_interval_seconds";

    /** 额度展示类型。 */
    public static final String QUOTA_DISPLAY_TYPE = "general_setting.quota_display_type";

    /** 自定义货币符号。 */
    public static final String CUSTOM_CURRENCY_SYMBOL = "general_setting.custom_currency_symbol";

    /** 自定义货币兑换率。 */
    public static final String CUSTOM_CURRENCY_EXCHANGE_RATE = "general_setting.custom_currency_exchange_rate";

    /** Go 默认文档链接。 */
    public static final String DEFAULT_DOCS_LINK = "https://docs.newapi.pro";

    /** Go 默认关闭保活 Ping。 */
    public static final String DEFAULT_PING_INTERVAL_ENABLED = "false";

    /** Go 默认保活间隔。 */
    public static final String DEFAULT_PING_INTERVAL_SECONDS = "60";

    /** Go 默认额度展示类型。 */
    public static final String DEFAULT_QUOTA_DISPLAY_TYPE = "USD";

    /** Go 默认自定义货币符号。 */
    public static final String DEFAULT_CUSTOM_CURRENCY_SYMBOL = "¤";

    /** Go 默认自定义货币兑换率。 */
    public static final String DEFAULT_CUSTOM_CURRENCY_EXCHANGE_RATE = "1.0";

    private GeneralSettingOptionKeys() {
    }
}
