package com.tingyao.ai.newapi.infrastructure.persistence.authz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("authz_roles")
public class AuthzRoleEntity {

    /** 角色 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 稳定角色键 */
    @TableField("`key`")
    private String key;

    /** 展示名称 */
    private String name;

    /** 角色说明 */
    private String description;

    /** 是否内置 */
    private Boolean builtIn;

    /** 是否启用 */
    private Boolean enabled;

    /** 排序值 */
    private Integer sort;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
