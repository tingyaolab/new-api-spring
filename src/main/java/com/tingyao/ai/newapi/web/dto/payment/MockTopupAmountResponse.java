package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/** 保持 Go 普通金额计算接口的 message/data 响应形状。 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class MockTopupAmountResponse {

    /** 保持 Go 普通金额接口的顶层字段顺序和命名。 */
    private final String message;
    private final String data;
    private final String requestId;

    public MockTopupAmountResponse(String message, String data, String requestId) {
        this.message = message;
        this.data = data;
        this.requestId = requestId;
    }

    public String getMessage() {
        return message;
    }

    public String getData() {
        return data;
    }

    public String getRequestId() {
        return requestId;
    }
}
