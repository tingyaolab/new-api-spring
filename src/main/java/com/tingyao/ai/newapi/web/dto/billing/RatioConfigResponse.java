package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.tingyao.ai.newapi.domain.billing.model.RatioExportSnapshot;

public class RatioConfigResponse {

    /** 请求是否成功。 */
    private final boolean success;
    /** 用户可见响应消息。 */
    private final String message;

    /** 对外公开的倍率配置。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final RatioExportSnapshot data;

    public RatioConfigResponse(boolean success, String message, RatioExportSnapshot data) {
        this.success = success;
        this.message = message;
        this.data = data;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public RatioExportSnapshot getData() {
        return data;
    }
}
