package com.tingyao.ai.newapi.domain.ranking.model;

import lombok.Getter;

import java.util.LinkedHashSet;
import java.util.Set;

/** 供应商排行榜计算中的可变聚合状态。 */
@Getter
public class RankingVendorAggregate {

    /** 供应商名称 */
    private final String name;
    /** 供应商图标 */
    private String icon;
    /** 当前周期 Token 总量 */
    private long totalTokens;
    /** 上一周期 Token 总量 */
    private long previousTokens;
    /** 当前周期有流量的模型 */
    private final Set<String> models = new LinkedHashSet<>();
    /** 当前周期流量最高模型 */
    private String topModel = "";
    /** 最高模型 Token 总量 */
    private long topModelTokens;

    public RankingVendorAggregate(String name, String icon) {
        this.name = name;
        this.icon = icon;
    }

    public void addCurrent(String modelName, long tokens, String vendorIcon) {
        totalTokens += tokens;
        models.add(modelName);
        if ((icon == null || icon.isBlank()) && vendorIcon != null && !vendorIcon.isBlank()) {
            icon = vendorIcon;
        }
        if (tokens > topModelTokens) {
            topModel = modelName;
            topModelTokens = tokens;
        }
    }

    public void addPrevious(long tokens) {
        previousTokens += tokens;
    }
}
