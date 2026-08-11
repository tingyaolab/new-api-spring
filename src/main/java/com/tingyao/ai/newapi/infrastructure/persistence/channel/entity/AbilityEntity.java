package com.tingyao.ai.newapi.infrastructure.persistence.channel.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("abilities")
public class AbilityEntity {

    /** 用户分组 */
    @TableField("`group`")
    private String abilityGroup;

    /** 模型名称 */
    private String model;

    /** 渠道 ID */
    private Integer channelId;

    /** 是否启用 */
    private Boolean enabled;

    /** 优先级 */
    private Long priority;

    /** 权重 */
    private Integer weight;

    /** 标签 */
    private String tag;
}
