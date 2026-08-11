package com.tingyao.ai.newapi.infrastructure.persistence.channel.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("channels")
public class ChannelEntity {

    /** 渠道 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 渠道类型 */
    private Integer type;

    /** 上游密钥密文 */
    private String keyCiphertext;

    /** 上游密钥随机数 */
    private String keyNonce;

    /** 上游密钥版本 */
    private Integer keyVersion;

    /** OpenAI 组织 ID */
    private String openaiOrganization;

    /** 测试模型 */
    private String testModel;

    /** 状态 */
    private Integer status;

    /** 渠道名称 */
    private String name;

    /** 权重 */
    private Integer weight;

    /** 优先级 */
    private Long priority;

    /** 是否自动禁用 */
    private Integer autoBan;

    /** 基础 URL */
    private String baseUrl;

    /** 其他信息 */
    private String other;

    /** 余额 */
    private BigDecimal balance;

    /** 余额更新时间 */
    private Long balanceUpdatedTime;

    /** 支持模型列表 */
    private String models;

    /** 模型映射 JSON */
    private String modelMapping;

    /** 状态码映射 JSON */
    private String statusCodeMapping;

    /** 渠道分组 */
    @TableField("`group`")
    private String channelGroup;

    /** 已使用额度 */
    private Long usedQuota;

    /** 标签 */
    private String tag;

    /** 额外设置 JSON */
    private String setting;

    /** 参数覆盖 JSON */
    private String paramOverride;

    /** 请求头覆盖 JSON */
    private String headerOverride;

    /** 其他设置 JSON */
    private String settings;

    /** 备注 */
    private String remark;

    /** 多 Key 信息 JSON */
    private String channelInfo;

    /** 扩展信息 */
    private String otherInfo;

    /** 响应时间 */
    private Integer responseTime;

    /** 创建时间 */
    private Long createdTime;

    /** 最后测试时间 */
    private Long testTime;
}
