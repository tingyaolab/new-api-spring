package com.tingyao.ai.newapi.domain.channel.test.model;

/** 渠道测试响应中的基础用量。 */
public class ChannelTestUsage {

    /** 输入令牌数。 */
    private final int promptTokens;
    /** 输出令牌数。 */
    private final int completionTokens;
    /** 总令牌数。 */
    private final int totalTokens;

    public ChannelTestUsage(int promptTokens, int completionTokens, int totalTokens) {
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = totalTokens;
    }

    public static ChannelTestUsage empty() {
        return new ChannelTestUsage(0, 0, 0);
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public int getTotalTokens() {
        return totalTokens;
    }

    public boolean isEmpty() {
        return promptTokens <= 0 && completionTokens <= 0 && totalTokens <= 0;
    }
}
