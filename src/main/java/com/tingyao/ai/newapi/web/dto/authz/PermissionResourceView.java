package com.tingyao.ai.newapi.web.dto.authz;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class PermissionResourceView {

    /** 资源键 */
    private final String resource;

    /** 展示文案键 */
    @JsonProperty("label_key")
    private final String labelKey;

    /** 资源动作列表 */
    private final List<PermissionActionView> actions;

    public PermissionResourceView(String resource, String labelKey, List<PermissionActionView> actions) {
        this.resource = resource;
        this.labelKey = labelKey;
        this.actions = actions;
    }

    public String getResource() {
        return resource;
    }

    public String getLabelKey() {
        return labelKey;
    }

    public List<PermissionActionView> getActions() {
        return actions;
    }
}
