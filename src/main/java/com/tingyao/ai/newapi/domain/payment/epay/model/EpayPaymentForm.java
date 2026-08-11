package com.tingyao.ai.newapi.domain.payment.epay.model;

import lombok.Getter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 前端提交到易支付网关的动态表单。 */
@Getter
public class EpayPaymentForm {

    /** 易支付表单提交地址。 */
    private final String url;

    /** 已完成签名的表单字段。 */
    private final Map<String, String> parameters;

    public EpayPaymentForm(String url, Map<String, String> parameters) {
        this.url = url;
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
