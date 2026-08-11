package com.tingyao.ai.newapi.infrastructure.persistence.option.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("options")
public class OptionEntity {

    /** 配置键 */
    @TableId(value = "`key`", type = IdType.INPUT)
    private String key;

    /** 配置值 */
    private String value;
}
