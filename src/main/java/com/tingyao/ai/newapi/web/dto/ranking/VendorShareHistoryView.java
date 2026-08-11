package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** 供应商份额历史序列。 */
@Getter
@AllArgsConstructor
public class VendorShareHistoryView {
    /** 按时间升序排列的供应商份额点 */
    private final List<VendorSharePointView> points;
    /** 图表供应商图例 */
    private final List<VendorShareVendorView> vendors;
    /** 实际存在数据的桶数量 */
    private final int buckets;
}
