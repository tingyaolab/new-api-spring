package com.tingyao.ai.newapi.web.dto.redemption;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** 管理员批量创建兑换码的请求字段。 */
@Getter
@Setter
public class RedemptionCreateRequest {

    /** 兑换码名称 */
    private String name;

    /** 每个兑换码兑换的额度 */
    private Integer quota;

    /** 批量生成数量 */
    private Integer count;

    /** 秒级过期时间，0 表示永不过期 */
    @JsonProperty("expired_time")
    private Long expiredTime;
}
