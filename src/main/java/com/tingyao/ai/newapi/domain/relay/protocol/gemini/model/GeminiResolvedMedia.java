package com.tingyao.ai.newapi.domain.relay.protocol.gemini.model;

/** Gemini 内联媒体解析结果。 */
public class GeminiResolvedMedia {

    /** 标准化后的媒体类型。 */
    private final String mimeType;

    /** 可直接发往上游的 Base64 数据。 */
    private final String base64Data;

    public GeminiResolvedMedia(String mimeType, String base64Data) {
        this.mimeType = mimeType;
        this.base64Data = base64Data;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getBase64Data() {
        return base64Data;
    }
}
