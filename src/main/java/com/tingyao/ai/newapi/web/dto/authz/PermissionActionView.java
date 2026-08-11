package com.tingyao.ai.newapi.web.dto.authz;

import com.fasterxml.jackson.annotation.JsonProperty;

public class PermissionActionView {

    /** 动作键 */
    private final String action;

    /** 展示文案键 */
    @JsonProperty("label_key")
    private final String labelKey;

    /** 说明文案键 */
    @JsonProperty("description_key")
    private final String descriptionKey;

    public PermissionActionView(String action, String labelKey, String descriptionKey) {
        this.action = action;
        this.labelKey = labelKey;
        this.descriptionKey = descriptionKey;
    }

    public String getAction() {
        return action;
    }

    public String getLabelKey() {
        return labelKey;
    }

    public String getDescriptionKey() {
        return descriptionKey;
    }
}
