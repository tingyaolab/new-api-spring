package com.tingyao.ai.newapi.web.dto.billing;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public class PricingResponse {
    /** 请求是否成功。 */
    private final boolean success;
    /** 可用模型定价列表。 */
    private final List<PricingModelView> data;
    /** 模型供应商列表。 */
    private final List<PricingVendorView> vendors;
    /** 用户可见分组倍率。 */
    private final Map<String, BigDecimal> groupRatio;
    /** 用户可用分组映射。 */
    private final Map<String, String> usableGroup;
    /** 支持的接口类型定义。 */
    private final Map<String, EndpointInfoView> supportedEndpoint;
    /** 自动选择渠道的分组。 */
    private final List<String> autoGroups;
    /** 全局定价版本。 */
    private final String pricingVersion;

    public PricingResponse(List<PricingModelView> data, List<PricingVendorView> vendors,
                           Map<String, BigDecimal> groupRatio, Map<String, String> usableGroup,
                           Map<String, EndpointInfoView> supportedEndpoint, List<String> autoGroups,
                           String pricingVersion) {
        this.success = true;
        this.data = data;
        this.vendors = vendors;
        this.groupRatio = groupRatio;
        this.usableGroup = usableGroup;
        this.supportedEndpoint = supportedEndpoint;
        this.autoGroups = autoGroups;
        this.pricingVersion = pricingVersion;
    }

    public boolean isSuccess() { return success; }
    public List<PricingModelView> getData() { return data; }
    public List<PricingVendorView> getVendors() { return vendors; }
    public Map<String, BigDecimal> getGroupRatio() { return groupRatio; }
    public Map<String, String> getUsableGroup() { return usableGroup; }
    public Map<String, EndpointInfoView> getSupportedEndpoint() { return supportedEndpoint; }
    public List<String> getAutoGroups() { return autoGroups; }
    public String getPricingVersion() { return pricingVersion; }
}
