package com.tingyao.ai.newapi.infrastructure.persistence.security.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("two_fa_backup_codes")
public class TwoFactorBackupCodeEntity {

    /** 记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 所属用户 ID */
    private Integer userId;

    /** 备用码 BCrypt 哈希 */
    private String codeHash;

    /** 是否已使用 */
    private Boolean isUsed;

    /** 使用时间 */
    private LocalDateTime usedAt;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
