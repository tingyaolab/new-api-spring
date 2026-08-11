package com.tingyao.ai.newapi.web.dto.setup;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 前端初始化向导提交的请求体。 */
public class SetupSubmitRequest {

    /** Root 用户名。 */
    @JsonProperty("username")
    private String username;

    /** Root 密码。 */
    @JsonProperty("password")
    private String password;

    /** 密码确认值。 */
    @JsonProperty("confirmPassword")
    private String confirmPassword;

    /** 是否启用自用模式。 */
    @JsonProperty("SelfUseModeEnabled")
    private boolean selfUseModeEnabled;

    /** 是否启用演示站点模式。 */
    @JsonProperty("DemoSiteEnabled")
    private boolean demoSiteEnabled;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    public boolean isSelfUseModeEnabled() {
        return selfUseModeEnabled;
    }

    public void setSelfUseModeEnabled(boolean selfUseModeEnabled) {
        this.selfUseModeEnabled = selfUseModeEnabled;
    }

    public boolean isDemoSiteEnabled() {
        return demoSiteEnabled;
    }

    public void setDemoSiteEnabled(boolean demoSiteEnabled) {
        this.demoSiteEnabled = demoSiteEnabled;
    }
}
