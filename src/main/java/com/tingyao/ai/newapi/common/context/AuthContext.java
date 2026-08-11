package com.tingyao.ai.newapi.common.context;

public class AuthContext {

    private final Integer userId;
    private final String username;
    private final String displayName;
    private final Integer role;
    private final Integer status;
    private final String userGroup;
    private final boolean useAccessToken;

    public AuthContext(Integer userId,
                       String username,
                       String displayName,
                       Integer role,
                       Integer status,
                       String userGroup,
                       boolean useAccessToken) {
        this.userId = userId;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.userGroup = userGroup;
        this.useAccessToken = useAccessToken;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Integer getRole() {
        return role;
    }

    public Integer getStatus() {
        return status;
    }

    public String getUserGroup() {
        return userGroup;
    }

    public boolean isUseAccessToken() {
        return useAccessToken;
    }
}
