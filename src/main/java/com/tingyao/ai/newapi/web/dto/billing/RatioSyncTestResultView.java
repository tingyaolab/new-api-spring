package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 单个上游的同步测试结果。 */
public class RatioSyncTestResultView {

    /** 上游展示名称。 */
    private final String name;
    /** 拉取状态。 */
    private final String status;
    /** 失败原因。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String error;

    public RatioSyncTestResultView(String name, String status, String error) {
        this.name = name;
        this.status = status;
        this.error = error;
    }
    public String getName() { return name; }
    public String getStatus() { return status; }
    public String getError() { return error; }
}
