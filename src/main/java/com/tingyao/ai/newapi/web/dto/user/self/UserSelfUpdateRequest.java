package com.tingyao.ai.newapi.web.dto.user.self;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.JsonNode;

/** 当前用户资料或偏好更新请求。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserSelfUpdateRequest {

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

    /** 资料字段是否存在类型错误 */
    private boolean invalidProfileFieldType;

    @JsonSetter("username")
    public void readUsername(JsonNode value) {
        username = readProfileText(value);
    }

    @JsonSetter("display_name")
    public void readDisplayName(JsonNode value) {
        displayName = readProfileText(value);
    }

    @JsonSetter("password")
    public void readPassword(JsonNode value) {
        password = readProfileText(value);
    }

    @JsonSetter("original_password")
    public void readOriginalPassword(JsonNode value) {
        originalPassword = readProfileText(value);
    }

    @JsonSetter("sidebar_modules")
    public void readSidebarModules(JsonNode value) {
        sidebarModulesPresent = true;
        sidebarModules = readOptionalText(value);
    }

    @JsonSetter("language")
    public void readLanguage(JsonNode value) {
        languagePresent = true;
        language = readOptionalText(value);
    }

    private String readProfileText(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            invalidProfileFieldType = true;
            return null;
        }
        return value.textValue();
    }

    private String readOptionalText(JsonNode value) {
        return value != null && value.isTextual() ? value.textValue() : null;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPassword() {
        return password;
    }

    public String getOriginalPassword() {
        return originalPassword;
    }

    public String getSidebarModules() {
        return sidebarModules;
    }

    public String getLanguage() {
        return language;
    }

    @JsonIgnore
    public boolean isSidebarModulesPresent() {
        return sidebarModulesPresent;
    }

    @JsonIgnore
    public boolean isLanguagePresent() {
        return languagePresent;
    }

    @JsonIgnore
    public boolean hasInvalidProfileFieldType() {
        return invalidProfileFieldType;
    }
}
