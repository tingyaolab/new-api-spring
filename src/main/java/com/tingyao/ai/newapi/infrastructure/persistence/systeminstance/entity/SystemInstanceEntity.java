package com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("system_instances")
public class SystemInstanceEntity {

    /** 节点名 */
    @TableId
    private String nodeName;

    /** 实例信息 JSON */
    private String info;

    /** 启动时间 */
    private Long startedAt;

    /** 最近心跳 */
    private Long lastSeenAt;

    /** 创建时间 */
    private Long createdAt;

    /** 更新时间 */
    private Long updatedAt;
}
