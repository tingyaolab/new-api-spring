package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 模型排行榜条目。 */
@Getter
@AllArgsConstructor
public class RankedModelView {
    /** 当前排名 */
    private final int rank;
    /** 上一周期排名 */
    private final Integer previousRank;
    /** 模型名称 */
    private final String modelName;
    /** 供应商名称 */
    private final String vendor;
    /** 供应商图标 */
    private final String vendorIcon;
    /** 排行类别，当前固定为 all */
    private final String category;
    /** 当前周期 Token 总量 */
    private final long totalTokens;
    /** 全站 Token 占比 */
    private final double share;
    /** 上一周期同比增长率 */
    private final double growthPct;
}
