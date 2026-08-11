package com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("redemptions")
public class RedemptionEntity {

    /** 兑换码 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 创建兑换码的管理员 ID */
    private Integer userId;

    /** 32 位兑换码密钥 */
    @TableField("`key`")
    private String key;

    /** 状态：1=启用，2=禁用，3=已使用 */
    private Integer status;

    /** 兑换码名称 */
    private String name;

    /** 兑换时调整的额度 */
    private Integer quota;

    /** 创建秒级时间戳 */
    private Long createdTime;

    /** 兑换秒级时间戳，0 表示未使用 */
    private Long redeemedTime;

    /** 使用兑换码的用户 ID，0 表示未使用 */
    private Integer usedUserId;

    /** 过期秒级时间戳，0 表示不过期 */
    private Long expiredTime;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
