package com.tingyao.ai.newapi.web.dto.authz;

import java.util.List;

public class PermissionCatalogView {

    /** 权限资源目录 */
    private final List<PermissionResourceView> resources;

    /** 内置角色目录 */
    private final List<PermissionRoleView> roles;

    public PermissionCatalogView(List<PermissionResourceView> resources, List<PermissionRoleView> roles) {
        this.resources = resources;
        this.roles = roles;
    }

    public List<PermissionResourceView> getResources() {
        return resources;
    }

    public List<PermissionRoleView> getRoles() {
        return roles;
    }
}
