package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 供应商历史图例汇总。 */
@Getter
@AllArgsConstructor
public class VendorShareVendorView {
    /** 供应商或 Others 名称 */
    private final String name;
    /** 当前周期 Token 总量 */
    private final long total;
    /** 当前周期全站份额 */
    private final double share;
}
