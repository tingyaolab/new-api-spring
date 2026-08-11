package com.tingyao.ai.newapi.infrastructure.persistence.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("users")
public class UserEntity {

    /** 用户 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户名 */
    private String username;

    /** 密码哈希 */
    private String password;

    /** 显示名 */
    private String displayName;

    /** 邮箱 */
    private String email;

    /** 角色：1=普通用户，10=管理员，100=Root */
    private Integer role;

    /** 状态：1=启用，2=禁用 */
    private Integer status;

    /** GitHub OAuth ID */
    private String githubId;

    /** Discord OAuth ID */
    private String discordId;

    /** OIDC ID */
    private String oidcId;

    /** WeChat ID */
    private String wechatId;

    /** Telegram ID */
    private String telegramId;

    /** LinuxDo OAuth ID */
    private String linuxDoId;

    /** 管理端访问令牌 */
    private String accessToken;

    /** 剩余额度 */
    private Integer quota;

    /** 已使用额度 */
    private Integer usedQuota;

    /** 请求总数 */
    private Integer requestCount;

    /** 用户分组 */
    @TableField("`group`")
    private String userGroup;

    /** 邀请码 */
    private String affCode;

    /** 邀请人数 */
    private Integer affCount;

    /** 邀请剩余额度 */
    private Integer affQuota;

    /** 邀请累计额度 */
    private Integer affHistory;

    /** 邀请人 ID */
    private Integer inviterId;

    /** Stripe 客户 ID */
    private String stripeCustomer;

    /** 用户设置 JSON */
    private String setting;

    /** 备注 */
    private String remark;

    /** 最后登录时间 */
    private Long lastLoginAt;

    /** 创建时间 */
    private Long createdAt;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
