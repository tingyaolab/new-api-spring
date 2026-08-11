package com.tingyao.ai.newapi.infrastructure.persistence.topup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("topups")
public class TopupEntity {

    /** 充值订单 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户 ID */
    private Integer userId;

    /** 归一化充值数量 */
    private Long amount;

    /** 订单金额快照 */
    private BigDecimal money;

    /** 本地订单号 */
    private String tradeNo;

    /** 支付方式 */
    private String paymentMethod;

    /** 支付提供方 */
    private String paymentProvider;

    /** 本地模拟会话标识 */
    private String mockSessionId;

    /** 订单状态 */
    private String status;

    /** 创建秒级时间戳 */
    private Long createTime;

    /** 完成秒级时间戳 */
    private Long completeTime;

    /** 完成订单的管理员 ID */
    private Integer completedBy;
}
