package com.tingyao.ai.newapi.domain.option.constant;

/** Go theme 模块的权威 Option key 和主题取值。 */
public final class ThemeOptionKeys {

    /** 前端主题配置键。 */
    public static final String FRONTEND = "theme.frontend";

    /** default 主题标识。 */
    public static final String DEFAULT_THEME = "default";

    /** classic 主题标识。 */
    public static final String CLASSIC_THEME = "classic";

    /** Go 的默认前端主题。 */
    public static final String DEFAULT_FRONTEND_THEME = CLASSIC_THEME;

    /** 判断主题值是否受 Go 支持。 */
    public static boolean isSupportedTheme(String value) {
        return DEFAULT_THEME.equals(value) || CLASSIC_THEME.equals(value);
    }

    private ThemeOptionKeys() {
    }
}
