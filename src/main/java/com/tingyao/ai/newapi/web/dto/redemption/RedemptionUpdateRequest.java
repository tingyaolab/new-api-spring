package com.tingyao.ai.newapi.web.dto.redemption;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** 管理员更新兑换码的请求字段。 */
@Getter
@Setter
public class RedemptionUpdateRequest {

    /** 兑换码 ID */
    private Integer id;

    /** 兑换码状态 */
    private Integer status;

    /** 兑换码名称 */
    private String name;

    /** 兑换额度 */
    private Integer quota;

    /** 秒级过期时间 */
    @JsonProperty("expired_time")
    private Long expiredTime;
}
