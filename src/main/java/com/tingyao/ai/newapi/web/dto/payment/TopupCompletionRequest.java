package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TopupCompletionRequest {

    /** 待结算的本地充值订单号 */
    @NotBlank(message = "trade_no must not be blank")
    @JsonProperty("trade_no")
    private String tradeNo;
}
