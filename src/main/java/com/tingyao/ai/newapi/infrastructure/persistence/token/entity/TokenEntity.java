package com.tingyao.ai.newapi.infrastructure.persistence.token.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("tokens")
public class TokenEntity {

    /** 令牌 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 所属用户 ID */
    private Integer userId;

    /** API Key 前缀 */
    private String keyPrefix;

    /** API Key 哈希 */
    private String keyHash;

    /** API Key 密文 */
    private String keyCiphertext;

    /** 状态：1=启用，2=禁用，3=过期，4=耗尽 */
    private Integer status;

    /** 令牌名称 */
    private String name;

    /** 剩余额度 */
    private Integer remainQuota;

    /** 是否无限额度 */
    private Boolean unlimitedQuota;

    /** 已使用额度 */
    private Integer usedQuota;

    /** 是否启用模型限制 */
    private Boolean modelLimitsEnabled;

    /** 模型限制列表 */
    private String modelLimits;

    /** 允许访问的 IP 列表 */
    private String allowIps;

    /** 令牌分组 */
    @TableField("`group`")
    private String tokenGroup;

    /** 是否允许跨组重试 */
    private Boolean crossGroupRetry;

    /** 创建时间 */
    private Long createdTime;

    /** 最后访问时间 */
    private Long accessedTime;

    /** 过期时间 */
    private Long expiredTime;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
