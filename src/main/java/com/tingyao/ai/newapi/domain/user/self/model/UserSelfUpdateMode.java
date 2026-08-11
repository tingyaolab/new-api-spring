package com.tingyao.ai.newapi.domain.user.self.model;

/** 当前用户更新分支。 */
public enum UserSelfUpdateMode {

    /** 侧栏设置 */
    SIDEBAR,

    /** 语言设置 */
    LANGUAGE,

    /** 基础资料 */
    PROFILE;

    public boolean isSettingUpdate() {
        return this == SIDEBAR || this == LANGUAGE;
    }
}
