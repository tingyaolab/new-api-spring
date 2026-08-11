package com.tingyao.ai.newapi.infrastructure.persistence.security.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("two_fas")
public class TwoFactorEntity {

    /** 记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 所属用户 ID */
    private Integer userId;

    /** TOTP 密钥，仅用于服务端校验 */
    private String secret;

    /** 是否已启用 */
    private Boolean isEnabled;

    /** 连续失败次数 */
    private Integer failedAttempts;

    /** 锁定截止时间 */
    private LocalDateTime lockedUntil;

    /** 最后一次成功验证时间 */
    private LocalDateTime lastUsedAt;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
