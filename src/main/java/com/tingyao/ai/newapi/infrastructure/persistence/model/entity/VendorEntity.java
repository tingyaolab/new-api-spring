package com.tingyao.ai.newapi.infrastructure.persistence.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("vendors")
public class VendorEntity {

    /** 供应商 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 供应商名称 */
    private String name;

    /** 描述 */
    private String description;

    /** 图标 */
    private String icon;

    /** 状态 */
    private Integer status;

    /** 创建时间 */
    private Long createdTime;

    /** 更新时间 */
    private Long updatedTime;

    /** 软删除时间 */
    private LocalDateTime deletedAt;
}
