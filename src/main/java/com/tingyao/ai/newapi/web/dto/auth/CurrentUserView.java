package com.tingyao.ai.newapi.web.dto.auth;

import com.fasterxml.jackson.annotation.JsonProperty;

public class CurrentUserView {

    private final Integer id;
    private final String username;

    @JsonProperty("display_name")
    private final String displayName;

    private final Integer role;
    private final Integer status;

    @JsonProperty("group")
    private final String userGroup;

    @JsonProperty("use_access_token")
    private final boolean useAccessToken;

    public CurrentUserView(Integer id,
                           String username,
                           String displayName,
                           Integer role,
                           Integer status,
                           String userGroup,
                           boolean useAccessToken) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.userGroup = userGroup;
        this.useAccessToken = useAccessToken;
    }

    public Integer getId() {
        return id;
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
