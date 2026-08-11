package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonInclude;

public class PricingVendorView {
    /** 供应商标识。 */
    private final int id;
    /** 供应商名称。 */
    private final String name;
    /** 供应商说明。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String description;
    /** 供应商图标。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String icon;

    public PricingVendorView(int id, String name, String description, String icon) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.icon = icon;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getIcon() { return icon; }
}
