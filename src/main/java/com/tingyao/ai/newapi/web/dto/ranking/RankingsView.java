package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class RankingsView {
    /** 模型榜 Top 20 */
    private final List<RankedModelView> models;
    /** 全部有流量的供应商榜 */
    private final List<RankedVendorView> vendors;
    /** 上升榜 Top 6 */
    private final List<RankingMoverView> topMovers;
    /** 下降榜 Top 6 */
    private final List<RankingMoverView> topDroppers;
    /** 模型用量历史 */
    private final ModelHistoryView modelsHistory;
    /** 供应商份额历史 */
    private final VendorShareHistoryView vendorShareHistory;
}
