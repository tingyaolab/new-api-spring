package com.tingyao.ai.newapi.domain.task.submission.model;

import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TaskSubmissionContext {

    /** 提交任务的用户 ID。 */
    private Integer userId;

    /** 提交时命中的令牌 ID。 */
    private Integer tokenId;

    /** 提交时的用户分组。 */
    private String group;

    /** 已选渠道 ID。 */
    private Integer channelId;

    /** 已选渠道类型。 */
    private Integer channelType;

    /** 适配器使用的平台标识。 */
    private String platform;

    /** 任务动作，例如 generate。 */
    private String action;

    /** 客户端请求的原始模型。 */
    private String originModelName;

    /** 映射到上游后的模型。 */
    private String upstreamModelName;

    /** 特殊轮询渠道需要复用的密钥。 */
    private String channelKey;

    /** 本次预扣费的资金来源。 */
    private String billingSource;

    /** 订阅资金来源对应的订阅 ID。 */
    private Integer subscriptionId;

    /** 当前请求已经确定的其他倍率。 */
    private Map<String, Double> otherRatios = new LinkedHashMap<>();

    /** 预扣费阶段生成的计费快照。 */
    private BillingSnapshot billingSnapshot;
}
