package com.tingyao.ai.newapi.web.dto.user;

public class UserManageResultView {

    private final Integer role;
    private final Integer status;

    public UserManageResultView(Integer role, Integer status) {
        this.role = role;
        this.status = status;
    }

    public Integer getRole() {
        return role;
    }

    public Integer getStatus() {
        return status;
    }
}
