package com.tingyao.ai.newapi.infrastructure.persistence.authz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("casbin_rule")
public class CasbinRuleEntity {

    /** 规则 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 策略类型 */
    private String ptype;

    /** subject */
    private String v0;

    /** resource */
    private String v1;

    /** action */
    private String v2;

    /** effect */
    private String v3;

    /** 预留字段 */
    private String v4;

    /** 预留字段 */
    private String v5;
}
