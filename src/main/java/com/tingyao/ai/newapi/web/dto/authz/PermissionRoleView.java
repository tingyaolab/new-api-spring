package com.tingyao.ai.newapi.web.dto.authz;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class PermissionRoleView {

    /** 角色键 */
    private final String key;

    /** 展示名称 */
    private final String name;

    /** 是否内置角色 */
    @JsonProperty("built_in")
    private final boolean builtIn;

    /** 是否超级角色 */
    private final boolean superuser;

    /** 角色基线授权 */
    private final Map<String, Map<String, Boolean>> grants;

    public PermissionRoleView(String key,
                              String name,
                              boolean builtIn,
                              boolean superuser,
                              Map<String, Map<String, Boolean>> grants) {
        this.key = key;
        this.name = name;
        this.builtIn = builtIn;
        this.superuser = superuser;
        this.grants = grants;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public boolean isSuperuser() {
        return superuser;
    }

    public Map<String, Map<String, Boolean>> getGrants() {
        return grants;
    }
}
