package com.tingyao.ai.newapi.web.dto.relay.rerank;

import com.fasterxml.jackson.databind.JsonNode;

/** OpenAI 兼容 Rerank 请求字段。 */
public class RerankRequest {

    /** 请求模型。 */
    private String model;

    /** 查询文本。 */
    private String query;

    /** 待排序文档。 */
    private JsonNode documents;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public JsonNode getDocuments() {
        return documents;
    }

    public void setDocuments(JsonNode documents) {
        this.documents = documents;
    }
}
