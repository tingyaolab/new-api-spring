package com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("subscription_plans")
public class SubscriptionPlanEntity {

    /** 套餐 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 标题 */
    private String title;

    /** 副标题 */
    private String subtitle;

    /** 套餐价格 */
    private BigDecimal priceAmount;

    /** 货币代码 */
    private String currency;

    /** 时长单位：year/month/day/hour/custom */
    private String durationUnit;

    /** 时长值 */
    private Integer durationValue;

    /** 自定义时长秒数 */
    private Long customSeconds;

    /** 是否启用 */
    private Boolean enabled;

    /** 排序值 */
    private Integer sortOrder;

    /** 是否允许余额支付 */
    private Boolean allowBalancePay;

    /** 是否允许钱包溢出扣费 */
    private Boolean allowWalletOverflow;

    /** Stripe 价格 ID */
    private String stripePriceId;

    /** Creem 产品 ID */
    private String creemProductId;

    /** Waffo Pancake 产品 ID */
    private String waffoPancakeProductId;

    /** 每用户最大购买次数，0=不限 */
    private Integer maxPurchasePerUser;

    /** 激活后升级分组 */
    private String upgradeGroup;

    /** 到期后降级分组 */
    private String downgradeGroup;

    /** 总额度，0=不限 */
    private Long totalAmount;

    /** 重置周期：never/daily/weekly/monthly/custom */
    private String quotaResetPeriod;

    /** 自定义重置秒数 */
    private Long quotaResetCustomSeconds;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
