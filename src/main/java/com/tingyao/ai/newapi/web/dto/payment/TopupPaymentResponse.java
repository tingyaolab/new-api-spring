package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Go 前端动态表单支付响应。 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class TopupPaymentResponse {

    /** 前端以 success 判断是否提交表单。 */
    private final String message;

    /** 提交到支付页的隐藏表单字段。 */
    private final Map<String, String> data;

    /** 表单提交地址。 */
    private final String url;

    /** 请求追踪 ID。 */
    private final String requestId;

    public TopupPaymentResponse(String message,
                                Map<String, String> data,
                                String url,
                                String requestId) {
        this.message = message;
        this.data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
        this.url = url;
        this.requestId = requestId;
    }

    public String getMessage() {
        return message;
    }

    public Map<String, String> getData() {
        return data;
    }

    public String getUrl() {
        return url;
    }

    public String getRequestId() {
        return requestId;
    }
}
