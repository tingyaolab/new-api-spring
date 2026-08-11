package com.tingyao.ai.newapi.support.auth.policy;

public class AuthzPermissionKey {

    /** 权限资源 */
    private final String resource;

    /** 权限动作 */
    private final String action;

    public AuthzPermissionKey(String resource, String action) {
        this.resource = resource;
        this.action = action;
    }

    public String getResource() {
        return resource;
    }

    public String getAction() {
        return action;
    }

    public String key() {
        return resource + "." + action;
    }
}
