package com.tingyao.ai.newapi.domain.task.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TaskBillingContext {

    @JsonProperty("model_price")
    private Double modelPrice;

    @JsonProperty("group_ratio")
    private Double groupRatio;

    @JsonProperty("model_ratio")
    private Double modelRatio;

    @JsonProperty("other_ratios")
    private Map<String, Double> otherRatios = new LinkedHashMap<>();

    @JsonProperty("origin_model_name")
    private String originModelName;

    @JsonProperty("per_call_billing")
    private Boolean perCallBilling;
}
