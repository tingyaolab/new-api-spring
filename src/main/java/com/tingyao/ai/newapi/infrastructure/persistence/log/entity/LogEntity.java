package com.tingyao.ai.newapi.infrastructure.persistence.log.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("logs")
public class LogEntity {

    /** 日志 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户 ID */
    private Integer userId;

    /** 令牌 ID */
    private Integer tokenId;

    /** 模型名称 */
    private String modelName;

    /** 用户名 */
    private String username;

    /** 令牌名称 */
    private String tokenName;

    /** 渠道 ID */
    private Integer channelId;

    /** 渠道名称 */
    @TableField(exist = false)
    private String channelName;

    /** 日志类型 */
    private Integer type;

    /** 日志内容 */
    private String content;

    /** 消耗额度 */
    private Integer quota;

    /** 提示 tokens */
    private Integer promptTokens;

    /** 补全 tokens */
    private Integer completionTokens;

    /** 耗时毫秒 */
    private Integer useTime;

    /** 是否流式 */
    private Boolean isStream;

    /** 分组 */
    @TableField("`group`")
    private String logGroup;

    /** 客户端 IP */
    private String ip;

    /** 请求 ID */
    private String requestId;

    /** 上游请求 ID */
    private String upstreamRequestId;

    /** 其他 JSON */
    private String other;

    /** 创建时间 */
    private Long createdAt;
}
