package com.tingyao.ai.newapi.domain.uptime.model;

/** Uptime Kuma 单个状态页分组配置。 */
public class UptimeKumaGroupConfig {

    /** Uptime Kuma 基础地址。 */
    private final String url;

    /** 状态页标识。 */
    private final String slug;

    /** 前端分类名称。 */
    private final String categoryName;

    public UptimeKumaGroupConfig(String url, String slug, String categoryName) {
        this.url = url;
        this.slug = slug;
        this.categoryName = categoryName;
    }

    public String getUrl() {
        return url;
    }

    public String getSlug() {
        return slug;
    }

    public String getCategoryName() {
        return categoryName;
    }
}
