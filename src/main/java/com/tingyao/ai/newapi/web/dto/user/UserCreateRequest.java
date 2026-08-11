package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public class UserCreateRequest {

    @NotBlank(message = "username must not be blank")
    @Size(max = 20, message = "username length must be less than or equal to 20")
    private String username;

    @NotBlank(message = "password must not be blank")
    @Size(min = 8, max = 20, message = "password length must be between 8 and 20")
    private String password;

    @JsonProperty("display_name")
    @Size(max = 20, message = "displayName length must be less than or equal to 20")
    private String displayName;

    private Integer role;

    @JsonProperty("admin_permissions")
    private Map<String, Map<String, Boolean>> adminPermissions;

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

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public Integer getRole() {
        return role;
    }

    public void setRole(Integer role) {
        this.role = role;
    }

    public Map<String, Map<String, Boolean>> getAdminPermissions() {
        return adminPermissions;
    }

    public void setAdminPermissions(Map<String, Map<String, Boolean>> adminPermissions) {
        this.adminPermissions = adminPermissions;
    }
}
