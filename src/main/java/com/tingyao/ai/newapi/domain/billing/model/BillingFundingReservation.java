package com.tingyao.ai.newapi.domain.billing.model;

import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;

/** 冻结一次预扣选定的资金源与 trust 旁路结果。 */
public class BillingFundingReservation {

    /** 结算阶段必须复用的资金源。 */
    private final FundingSource fundingSource;

    /** 是否按信任额度跳过本次预扣。 */
    private final boolean trustQuotaBypassed;

    public BillingFundingReservation(FundingSource fundingSource, boolean trustQuotaBypassed) {
        this.fundingSource = fundingSource;
        this.trustQuotaBypassed = trustQuotaBypassed;
    }

    public FundingSource getFundingSource() {
        return fundingSource;
    }

    public boolean isTrustQuotaBypassed() {
        return trustQuotaBypassed;
    }
}
