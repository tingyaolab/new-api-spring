package com.tingyao.ai.newapi.web.dto;

import jakarta.validation.constraints.NotNull;

public class PaymentComplianceConfirmRequest {

    @NotNull
    private Boolean confirmed;

    public Boolean getConfirmed() {
        return confirmed;
    }

    public void setConfirmed(Boolean confirmed) {
        this.confirmed = confirmed;
    }
}
