package com.tingyao.ai.newapi.web.dto;

public class PaymentComplianceView {

    private final boolean confirmed;
    private final String termsVersion;
    private final long confirmedAt;
    private final Integer confirmedBy;

    public PaymentComplianceView(boolean confirmed, String termsVersion, long confirmedAt, Integer confirmedBy) {
        this.confirmed = confirmed;
        this.termsVersion = termsVersion;
        this.confirmedAt = confirmedAt;
        this.confirmedBy = confirmedBy;
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public long getConfirmedAt() {
        return confirmedAt;
    }

    public Integer getConfirmedBy() {
        return confirmedBy;
    }
}
