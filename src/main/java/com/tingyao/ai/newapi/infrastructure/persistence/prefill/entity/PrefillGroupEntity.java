package com.tingyao.ai.newapi.infrastructure.persistence.prefill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("prefill_groups")
public class PrefillGroupEntity {

    /** 分组 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 分组名称 */
    private String name;

    /** 分组类型 */
    private String type;

    /** JSON 格式的预填项 */
    private String items;

    /** 分组描述 */
    private String description;

    /** 创建时间戳 */
    private Long createdTime;

    /** 更新时间戳 */
    private Long updatedTime;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
