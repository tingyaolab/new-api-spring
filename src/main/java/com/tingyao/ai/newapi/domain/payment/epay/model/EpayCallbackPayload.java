package com.tingyao.ai.newapi.domain.payment.epay.model;

import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.Map;

/** 已通过签名校验的易支付回调字段。 */
@Getter
public class EpayCallbackPayload {

    /** 实际支付类型。 */
    private final String type;

    /** 易支付平台交易号。 */
    private final String tradeNo;

    /** 本地交易号。 */
    private final String serviceTradeNo;

    /** 商品名称。 */
    private final String name;

    /** 回调金额文本。 */
    private final String money;

    /** 易支付交易状态。 */
    private final String tradeStatus;

    public EpayCallbackPayload(String type,
                               String tradeNo,
                               String serviceTradeNo,
                               String name,
                               String money,
                               String tradeStatus) {
        this.type = type;
        this.tradeNo = tradeNo;
        this.serviceTradeNo = serviceTradeNo;
        this.name = name;
        this.money = money;
        this.tradeStatus = tradeStatus;
    }

    /** 持久化时只保留业务字段，不保存签名和完整原始参数。 */
    public Map<String, String> toProviderPayload() {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("type", type);
        payload.put("trade_no", tradeNo);
        payload.put("out_trade_no", serviceTradeNo);
        payload.put("name", name);
        payload.put("money", money);
        payload.put("trade_status", tradeStatus);
        return payload;
    }
}
