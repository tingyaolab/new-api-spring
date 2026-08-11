package com.tingyao.ai.newapi.infrastructure.persistence.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("tasks")
public class TaskEntity {

    /** 数据库主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 创建时间戳。 */
    private Long createdAt;

    /** 更新时间戳。 */
    private Long updatedAt;

    /** 对外公开的 task_xxx 标识。 */
    private String taskId;

    /** 任务平台，例如 kling、suno、mj。 */
    private String platform;

    /** 任务所属用户 ID。 */
    private Integer userId;

    /** 提交时的用户分组。 */
    @TableField("`group`")
    private String group;

    /** 选中的渠道 ID。 */
    private Integer channelId;

    /** 预扣或最终结算额度。 */
    private Integer quota;

    /** 任务动作，例如 generate。 */
    private String action;

    /** NOT_START, SUBMITTED, QUEUED, IN_PROGRESS, SUCCESS, FAILURE, UNKNOWN. */
    private String status;

    /** 上游或本地超时失败原因。 */
    private String failReason;

    /** 提交时间戳。 */
    private Long submitTime;

    /** 开始时间戳，未开始为 0。 */
    private Long startTime;

    /** 完成时间戳，未终态为 0。 */
    private Long finishTime;

    /** 上游进度文本，通常为百分比。 */
    private String progress;

    /** 可公开返回的任务属性 JSON。 */
    private String properties;

    /** 上游 ID、密钥和计费快照 JSON。 */
    private String privateData;

    /** 脱敏后的上游响应 JSON。 */
    private String data;
}
