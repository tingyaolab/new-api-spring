package com.tingyao.ai.newapi.web.dto.redemption;

import lombok.Getter;
import lombok.Setter;

/** 用户提交的兑换码请求。 */
@Getter
@Setter
public class RedemptionRedeemRequest {

    /** 32 位兑换码密钥 */
    private String key;
}
