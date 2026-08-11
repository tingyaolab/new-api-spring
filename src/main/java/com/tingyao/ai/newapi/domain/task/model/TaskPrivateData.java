package com.tingyao.ai.newapi.domain.task.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TaskPrivateData {

    /** 仅供内部轮询使用的上游密钥。 */
    private String key;

    /** 上游真实任务 ID，对外只返回公开 task_id。 */
    @JsonProperty("upstream_task_id")
    private String upstreamTaskId;

    @JsonProperty("result_url")
    private String resultUrl;

    @JsonProperty("billing_source")
    private String billingSource;

    @JsonProperty("subscription_id")
    private Integer subscriptionId;

    @JsonProperty("token_id")
    private Integer tokenId;

    @JsonProperty("node_name")
    private String nodeName;

    @JsonProperty("billing_context")
    private TaskBillingContext billingContext;

    public String resolveUpstreamTaskId(String publicTaskId) {
        if (upstreamTaskId == null || upstreamTaskId.isBlank()) {
            return publicTaskId;
        }
        return upstreamTaskId;
    }
}
