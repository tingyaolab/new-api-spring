package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public class TopupOrderView {

    private final Integer id;

    @JsonProperty("user_id")
    private final Integer userId;

    private final Long amount;
    private final BigDecimal money;

    @JsonProperty("trade_no")
    private final String tradeNo;

    @JsonProperty("payment_method")
    private final String paymentMethod;

    @JsonProperty("payment_provider")
    private final String paymentProvider;

    @JsonProperty("create_time")
    private final Long createTime;

    @JsonProperty("complete_time")
    private final Long completeTime;

    private final String status;

    public TopupOrderView(Integer id,
                           Integer userId,
                           Long amount,
                           BigDecimal money,
                           String tradeNo,
                           String paymentMethod,
                           String paymentProvider,
                           Long createTime,
                           Long completeTime,
                           String status) {
        this.id = id;
        this.userId = userId;
        this.amount = amount;
        this.money = money;
        this.tradeNo = tradeNo;
        this.paymentMethod = paymentMethod;
        this.paymentProvider = paymentProvider;
        this.createTime = createTime;
        this.completeTime = completeTime;
        this.status = status;
    }

    public Integer getId() {
        return id;
    }

    public Integer getUserId() {
        return userId;
    }

    public Long getAmount() {
        return amount;
    }

    public BigDecimal getMoney() {
        return money;
    }

    public String getTradeNo() {
        return tradeNo;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public String getPaymentProvider() {
        return paymentProvider;
    }

    public Long getCreateTime() {
        return createTime;
    }

    public Long getCompleteTime() {
        return completeTime;
    }

    public String getStatus() {
        return status;
    }
}
