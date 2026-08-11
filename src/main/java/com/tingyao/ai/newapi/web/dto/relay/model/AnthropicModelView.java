package com.tingyao.ai.newapi.web.dto.relay.model;

/** Anthropic 模型响应。 */
public class AnthropicModelView {

    /** 模型标识 */
    private final String id;

    /** 固定创建时间 */
    private final String createdAt;

    /** 模型显示名称 */
    private final String displayName;

    /** 模型对象类型 */
    private final String type;

    public AnthropicModelView(String id, String createdAt, String displayName, String type) {
        this.id = id;
        this.createdAt = createdAt;
        this.displayName = displayName;
        this.type = type;
    }

    public String getId() { return id; }

    public String getCreatedAt() { return createdAt; }

    public String getDisplayName() { return displayName; }

    public String getType() { return type; }
}
