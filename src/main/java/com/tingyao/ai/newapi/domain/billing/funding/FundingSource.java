package com.tingyao.ai.newapi.domain.billing.funding;

public interface FundingSource {

    String source();

    void preConsume(int amount);

    int preConsumedAmount();

    void settle(int delta);

    void refund();
}
