package com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("subscription_orders")
public class SubscriptionOrderEntity {

    /** 订单 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户 ID */
    private Integer userId;

    /** 套餐 ID */
    private Integer planId;

    /** 支付金额 */
    private Double money;

    /** 交易号 */
    private String tradeNo;

    /** 支付方式 */
    private String paymentMethod;

    /** 支付提供商 */
    private String paymentProvider;

    /** 状态：pending/success/failed/expired */
    private String status;

    /** 支付提供商负载 */
    private String providerPayload;

    /** 创建时间 */
    private Long createTime;

    /** 完成时间 */
    private Long completeTime;
}
