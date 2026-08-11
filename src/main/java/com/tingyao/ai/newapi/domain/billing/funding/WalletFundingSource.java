package com.tingyao.ai.newapi.domain.billing.funding;

import com.tingyao.ai.newapi.domain.billing.accounting.WalletFundingService;

public class WalletFundingSource implements FundingSource {

    public static final String SOURCE = "wallet";

    private final WalletFundingService walletFundingService;
    private final Integer userId;
    private final Integer tokenId;
    private int preConsumed;

    public WalletFundingSource(WalletFundingService walletFundingService, Integer userId, Integer tokenId) {
        this.walletFundingService = walletFundingService;
        this.userId = userId;
        this.tokenId = tokenId;
    }

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public void preConsume(int amount) {
        walletFundingService.reserve(userId, tokenId, amount);
        preConsumed = amount;
    }

    @Override
    public int preConsumedAmount() {
        return preConsumed;
    }

    @Override
    public void settle(int delta) {
        if (delta > 0) {
            walletFundingService.reserve(userId, tokenId, delta);
        } else if (delta < 0) {
            walletFundingService.refund(userId, tokenId, -delta);
        }
    }

    @Override
    public void refund() {
        walletFundingService.refund(userId, tokenId, preConsumed);
    }
}
