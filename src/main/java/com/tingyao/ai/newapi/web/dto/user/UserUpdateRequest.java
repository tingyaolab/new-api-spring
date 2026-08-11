package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public class UserUpdateRequest {

    @NotNull(message = "id must not be null")
    private Integer id;

    @NotBlank(message = "username must not be blank")
    @Size(max = 20, message = "username length must be less than or equal to 20")
    private String username;

    @JsonProperty("display_name")
    @Size(max = 20, message = "displayName length must be less than or equal to 20")
    private String displayName;

    @Size(min = 8, max = 20, message = "password length must be between 8 and 20")
    private String password;

    @JsonProperty("group")
    private String userGroup;

    @Size(max = 255, message = "remark length must be less than or equal to 255")
    private String remark;

    private Integer role;

    @JsonProperty("admin_permissions")
    private Map<String, Map<String, Boolean>> adminPermissions;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getUserGroup() {
        return userGroup;
    }

    public void setUserGroup(String userGroup) {
        this.userGroup = userGroup;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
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
