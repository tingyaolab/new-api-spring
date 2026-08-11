package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 模型排名变化条目。 */
@Getter
@AllArgsConstructor
public class RankingMoverView {
    /** 模型名称 */
    private final String modelName;
    /** 供应商名称 */
    private final String vendor;
    /** 供应商图标 */
    private final String vendorIcon;
    /** 排名变化，正数为上升 */
    private final int rankDelta;
    /** 当前排名 */
    private final int currentRank;
    /** Token 用量增长率 */
    private final double growthPct;
}
