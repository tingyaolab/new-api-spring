package com.tingyao.ai.newapi.infrastructure.persistence.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("models")
public class ModelEntity {

    /** 模型 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 模型名称 */
    private String modelName;

    /** 描述 */
    private String description;

    /** 图标 */
    private String icon;

    /** 标签 */
    private String tags;

    /** 供应商 ID */
    private Integer vendorId;

    /** 端点配置 JSON */
    private String endpoints;

    /** 状态 */
    private Integer status;

    /** 是否同步官方模型 */
    private Integer syncOfficial;

    /** 命名匹配规则 */
    private Integer nameRule;

    /** 创建时间 */
    private Long createdTime;

    /** 更新时间 */
    private Long updatedTime;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
