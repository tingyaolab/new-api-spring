package com.tingyao.ai.newapi.web.dto.relay;

import java.util.List;

public class OpenAiModelView {

    /** 模型标识 */
    private final String id;

    /** OpenAI 对象类型 */
    private final String object;

    /** 固定创建时间戳 */
    private final Long created;

    /** 首选渠道所有者 */
    private final String ownedBy;

    /** 支持的端点类型 */
    private final List<String> supportedEndpointTypes;

    public OpenAiModelView(String id,
                           String object,
                           Long created,
                           String ownedBy,
                           List<String> supportedEndpointTypes) {
        this.id = id;
        this.object = object;
        this.created = created;
        this.ownedBy = ownedBy;
        this.supportedEndpointTypes = supportedEndpointTypes;
    }

    public String getId() {
        return id;
    }

    public String getObject() {
        return object;
    }

    public Long getCreated() {
        return created;
    }

    public String getOwnedBy() {
        return ownedBy;
    }

    public List<String> getSupportedEndpointTypes() {
        return supportedEndpointTypes;
    }
}
