package com.tingyao.ai.newapi.infrastructure.persistence.security.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("passkey_credentials")
public class PasskeyCredentialEntity {

    /** 凭证记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 所属用户 ID */
    private Integer userId;

    /** Base64 编码的凭证 ID */
    private String credentialId;

    /** Base64 编码的 COSE 公钥 */
    private String publicKey;

    /** 认证器证明类型 */
    private String attestationType;

    /** Base64 编码的认证器 AAGUID */
    private String aaguid;

    /** 认证器签名计数器 */
    private Long signCount;

    /** 是否检测到克隆风险 */
    private Boolean cloneWarning;

    /** 是否验证过用户在场 */
    private Boolean userPresent;

    /** 是否完成用户验证 */
    private Boolean userVerified;

    /** 是否支持凭证备份 */
    private Boolean backupEligible;

    /** 凭证当前是否已备份 */
    private Boolean backupState;

    /** JSON 编码的认证器传输方式 */
    private String transports;

    /** 认证器绑定类型 */
    private String attachment;

    /** 最后一次使用时间 */
    private LocalDateTime lastUsedAt;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
