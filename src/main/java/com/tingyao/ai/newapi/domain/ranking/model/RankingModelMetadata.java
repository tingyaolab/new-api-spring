package com.tingyao.ai.newapi.domain.ranking.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 排行榜展示所需的模型元数据。 */
@Getter
@AllArgsConstructor
public class RankingModelMetadata {
    /** 供应商名称 */
    private final String vendor;
    /** 供应商图标 */
    private final String vendorIcon;
}
