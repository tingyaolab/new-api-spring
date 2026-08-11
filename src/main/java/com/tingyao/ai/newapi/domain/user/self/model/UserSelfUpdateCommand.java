package com.tingyao.ai.newapi.domain.user.self.model;

import lombok.Getter;
import lombok.Setter;

/** 当前用户更新命令。 */
@Getter
@Setter
public class UserSelfUpdateCommand {

    /** 新用户名 */
    private String username;

    /** 新显示名 */
    private String displayName;

    /** 新密码 */
    private String password;

    /** 原密码 */
    private String originalPassword;

    /** 侧栏配置 JSON 字符串 */
    private String sidebarModules;

    /** 语言偏好 */
    private String language;

    /** 是否包含侧栏字段 */
    private boolean sidebarModulesPresent;

    /** 是否包含语言字段 */
    private boolean languagePresent;
}
