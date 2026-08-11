package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** 模型用量历史序列。 */
@Getter
@AllArgsConstructor
public class ModelHistoryView {
    /** 按时间升序排列的模型用量点 */
    private final List<ModelHistoryPointView> points;
    /** 图表模型图例 */
    private final List<ModelHistoryModelView> models;
    /** 实际存在数据的桶数量 */
    private final int buckets;
}
