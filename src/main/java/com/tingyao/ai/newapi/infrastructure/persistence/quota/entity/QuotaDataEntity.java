package com.tingyao.ai.newapi.infrastructure.persistence.quota.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("quota_data")
public class QuotaDataEntity {

    /** 记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 用户 ID */
    private Integer userId;

    /** 用户名 */
    private String username;

    /** 模型名称 */
    private String modelName;

    /** 令牌 ID */
    private Integer tokenId;

    /** 渠道 ID */
    private Integer channelId;

    /** 节点名称 */
    private String nodeName;

    /** 使用分组 */
    private String useGroup;

    /** Token 消耗量 */
    private Integer tokenUsed;

    /** 请求次数 */
    private Integer count;

    /** 消耗额度 */
    private Integer quota;

    /** 创建时间 */
    private Long createdAt;
}
