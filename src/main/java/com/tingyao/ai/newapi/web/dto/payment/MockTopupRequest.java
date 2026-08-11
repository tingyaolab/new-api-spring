package com.tingyao.ai.newapi.web.dto.payment;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MockTopupRequest {

    /** 用户按当前展示类型填写的充值数量 */
    @NotNull(message = "amount must not be null")
    @Min(value = 1, message = "amount must be greater than zero")
    private Long amount;
}
