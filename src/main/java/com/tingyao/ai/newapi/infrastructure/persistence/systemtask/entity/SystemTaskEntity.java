package com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import lombok.Getter;
import lombok.Setter;
@Getter
@Setter
@TableName("system_tasks")
public class SystemTaskEntity {

    /** 任务行 ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 业务任务 ID */
    private String taskId;

    /** 任务类型 */
    private String type;

    /** 状态：pending/running/succeeded/failed */
    private String status;

    /** 活跃任务去重键 */
    private String activeKey;

    /** 任务载荷 JSON */
    private String payload;

    /** 进度状态 JSON */
    private String state;

    /** 执行结果 JSON */
    private String result;

    /** 错误信息 */
    private String error;

    /** 锁持有者 */
    private String lockedBy;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
