package com.tingyao.ai.newapi.web.dto.prefill;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;

@Getter
public class PrefillGroupView {

    /** 分组 ID */
    private final Integer id;

    /** 分组名称 */
    private final String name;

    /** 分组类型 */
    private final String type;

    /** 原样返回预填 JSON */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final JsonNode items;

    /** 分组描述 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final String description;

    /** 创建时间戳 */
    @JsonProperty("created_time")
    private final Long createdTime;

    /** 更新时间戳 */
    @JsonProperty("updated_time")
    private final Long updatedTime;

    public PrefillGroupView(Integer id,
                            String name,
                            String type,
                            JsonNode items,
                            String description,
                            Long createdTime,
                            Long updatedTime) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.items = items;
        this.description = description;
        this.createdTime = createdTime;
        this.updatedTime = updatedTime;
    }
}
