package com.tingyao.ai.newapi.web.dto.prefill;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PrefillGroupUpdateRequest {

    /** 分组 ID */
    private Integer id;

    /** 分组名称 */
    private String name;

    /** 分组类型 */
    private String type;

    /** 预填 JSON 数据 */
    private JsonNode items;

    /** 分组描述 */
    private String description;
}
