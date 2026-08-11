package com.tingyao.ai.newapi.web.dto.relay.model;

import java.util.List;

/** Anthropic 模型列表响应。 */
public class AnthropicModelListView {

    /** 可用模型列表 */
    private final List<AnthropicModelView> data;

    /** 首个模型标识 */
    private final String firstId;

    /** 是否存在下一页 */
    private final boolean hasMore;

    /** 末个模型标识 */
    private final String lastId;

    public AnthropicModelListView(List<AnthropicModelView> data,
                                  String firstId,
                                  boolean hasMore,
                                  String lastId) {
        this.data = data;
        this.firstId = firstId;
        this.hasMore = hasMore;
        this.lastId = lastId;
    }

    public List<AnthropicModelView> getData() { return data; }

    public String getFirstId() { return firstId; }

    public boolean isHasMore() { return hasMore; }

    public String getLastId() { return lastId; }
}
