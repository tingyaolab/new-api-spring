package com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("user_subscriptions")
public class UserSubscriptionEntity {

    /** 订阅记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户 ID */
    private Integer userId;

    /** 套餐 ID */
    private Integer planId;

    /** 总额度，0=不限 */
    private Long amountTotal;

    /** 已使用额度 */
    private Long amountUsed;

    /** 开始时间 */
    private Long startTime;

    /** 结束时间 */
    private Long endTime;

    /** 状态：active/expired/cancelled */
    private String status;

    /** 来源：order/admin/balance */
    private String source;

    /** 上次重置时间 */
    private Long lastResetTime;

    /** 下次重置时间 */
    private Long nextResetTime;

    /** 激活后升级分组 */
    private String upgradeGroup;

    /** 激活前用户分组 */
    private String prevUserGroup;

    /** 到期后降级分组 */
    private String downgradeGroup;

    /** 是否允许钱包溢出扣费 */
    private Boolean allowWalletOverflow;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
