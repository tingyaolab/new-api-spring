package com.tingyao.ai.newapi.domain.payment.topup.model;

/** 兼容 Go 钱包字段的普通支付方式展示。 */
public class MockTopupPaymentMethod {

    /** 与 Go 前端普通支付分支对应的展示字段。 */
    private final String name;
    private final String icon;
    private final String type;
    private final String color;
    private final Long minTopup;

    public MockTopupPaymentMethod(String name, String type, Long minTopup) {
        this(name, "", type, "", minTopup);
    }

    public MockTopupPaymentMethod(String name, String icon, String type, String color, Long minTopup) {
        this.name = name;
        this.icon = icon;
        this.type = type;
        this.color = color;
        this.minTopup = minTopup;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public String getIcon() {
        return icon;
    }

    public String getColor() {
        return color;
    }

    public Long getMinTopup() {
        return minTopup;
    }
}
