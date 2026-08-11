package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 模型用量历史点。 */
@Getter
@AllArgsConstructor
public class ModelHistoryPointView {
    /** UTC 时间戳 */
    private final String ts;
    /** 图表横轴标签 */
    private final String label;
    /** 模型名称 */
    private final String model;
    /** 供应商名称 */
    private final String vendor;
    /** 桶内 Token 总量 */
    private final long tokens;
}
