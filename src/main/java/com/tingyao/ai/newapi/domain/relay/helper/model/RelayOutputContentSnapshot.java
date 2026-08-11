package com.tingyao.ai.newapi.domain.relay.helper.model;

/** 非流式响应中用于本地用量估算的输出内容摘要。 */
public class RelayOutputContentSnapshot {

    private final String outputText;
    private final int imageCount;

    public RelayOutputContentSnapshot(String outputText, int imageCount) {
        this.outputText = outputText;
        this.imageCount = imageCount;
    }

    public String getOutputText() {
        return outputText;
    }

    public int getImageCount() {
        return imageCount;
    }
}
