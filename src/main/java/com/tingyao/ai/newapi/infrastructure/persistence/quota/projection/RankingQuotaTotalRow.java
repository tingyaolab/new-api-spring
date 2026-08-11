package com.tingyao.ai.newapi.infrastructure.persistence.quota.projection;

import lombok.Getter;
import lombok.Setter;

/** 排行榜模型用量汇总。 */
@Getter
@Setter
public class RankingQuotaTotalRow {

    /** 模型名称 */
    private String modelName;

    /** Token 总量 */
    private Long totalTokens;
}
