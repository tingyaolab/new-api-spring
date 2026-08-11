package com.tingyao.ai.newapi.infrastructure.persistence.setup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("setups")
public class SetupEntity {

    /** 记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 初始化时版本号 */
    private String version;

    /** 初始化时间 */
    private Long initializedAt;
}
