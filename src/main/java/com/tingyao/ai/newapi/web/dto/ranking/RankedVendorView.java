package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 供应商排行榜条目。 */
@Getter
@AllArgsConstructor
public class RankedVendorView {
    /** 当前排名 */
    private final int rank;
    /** 供应商名称 */
    private final String vendor;
    /** 供应商图标 */
    private final String vendorIcon;
    /** 当前周期 Token 总量 */
    private final long totalTokens;
    /** 全站 Token 占比 */
    private final double share;
    /** 上一周期同比增长率 */
    private final double growthPct;
    /** 有流量的模型数量 */
    private final int modelsCount;
    /** 流量最高的模型 */
    private final String topModel;
}
