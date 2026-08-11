package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 供应商份额历史点。 */
@Getter
@AllArgsConstructor
public class VendorSharePointView {
    /** UTC 时间戳 */
    private final String ts;
    /** 图表横轴标签 */
    private final String label;
    /** 供应商或 Others 名称 */
    private final String vendor;
    /** 桶内供应商份额 */
    private final double share;
    /** 桶内 Token 总量 */
    private final long tokens;
}
