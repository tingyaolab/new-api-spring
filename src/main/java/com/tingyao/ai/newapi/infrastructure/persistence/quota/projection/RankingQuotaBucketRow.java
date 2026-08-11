package com.tingyao.ai.newapi.infrastructure.persistence.quota.projection;

import lombok.Getter;
import lombok.Setter;

/** 排行榜模型分桶用量。 */
@Getter
@Setter
public class RankingQuotaBucketRow {

    /** 模型名称 */
    private String modelName;

    /** 分桶起始秒时间戳 */
    private Long bucket;

    /** 桶内 Token 总量 */
    private Long tokens;
}
