package com.tingyao.ai.newapi.web.dto.payment;

import lombok.Getter;
import lombok.Setter;

/** Go /api/user/aff_transfer 的请求体。 */
@Getter
@Setter
public class AffiliateTransferRequest {

    /** 待转入钱包的返利额度。 */
    private Integer quota;
}
