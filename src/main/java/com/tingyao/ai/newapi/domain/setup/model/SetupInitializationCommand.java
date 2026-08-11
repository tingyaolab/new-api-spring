package com.tingyao.ai.newapi.domain.setup.model;

/** 首次安装时提交的管理员账号和运行模式。 */
public class SetupInitializationCommand {

    private String username;
    private String password;
    private String confirmPassword;
    private boolean selfUseModeEnabled;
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
