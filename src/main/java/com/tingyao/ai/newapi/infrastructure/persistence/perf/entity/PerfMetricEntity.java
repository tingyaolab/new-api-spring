package com.tingyao.ai.newapi.infrastructure.persistence.perf.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("perf_metrics")
public class PerfMetricEntity {

    /** 性能指标 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 模型名称 */
    private String modelName;

    /** 使用分组 */
    @TableField("`group`")
    private String group;

    /** 聚合桶时间戳 */
    private Long bucketTs;

    /** 请求次数 */
    private Long requestCount;

    /** 成功次数 */
    private Long successCount;

    /** 总延迟毫秒数 */
    private Long totalLatencyMs;

    /** 首 Token 延迟总和 */
    private Long ttftSumMs;

    /** 首 Token 样本数 */
    private Long ttftCount;

    /** 输出 Token 数 */
    private Long outputTokens;

    /** 生成耗时毫秒数 */
    private Long generationMs;
}
