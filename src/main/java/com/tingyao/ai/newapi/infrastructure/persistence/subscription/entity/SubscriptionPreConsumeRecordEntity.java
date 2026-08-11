package com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("subscription_pre_consume_records")
public class SubscriptionPreConsumeRecordEntity {

    /** 记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 请求 ID，幂等键 */
    private String requestId;

    /** 用户 ID */
    private Integer userId;

    /** 用户订阅 ID */
    private Integer userSubscriptionId;

    /** 预扣额度 */
    private Long preConsumed;

    /** 状态：consumed/refunded */
    private String status;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
