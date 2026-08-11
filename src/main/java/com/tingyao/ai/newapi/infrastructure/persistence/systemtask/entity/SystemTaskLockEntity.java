package com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import lombok.Getter;
import lombok.Setter;
@Getter
@Setter
@TableName("system_task_locks")
public class SystemTaskLockEntity {

    /** 任务类型锁 */
    @TableId(type = IdType.INPUT)
    private String type;

    /** 当前任务 ID */
    private String taskId;

    /** 锁持有者 */
    private String lockedBy;

    /** 租约过期时间 */
    private Long lockedUntil;

    /** 更新时间 */
    private Long updatedAt;
}
