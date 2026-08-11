package com.tingyao.ai.newapi.web.dto.ranking;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 模型历史图例汇总。 */
@Getter
@AllArgsConstructor
public class ModelHistoryModelView {
    /** 模型或 Others 名称 */
    private final String name;
    /** 供应商名称 */
    private final String vendor;
    /** 当前周期 Token 总量 */
    private final long total;
}
